#![forbid(unsafe_code)]

use std::io::{self, BufRead, Write};

fn format_timings(timings: &[i32]) -> String {
    let mut s = String::with_capacity(timings.len() * 5);
    for (idx, &t) in timings.iter().enumerate() {
        if idx > 0 {
            s.push(',');
        }
        s.push_str(&t.to_string());
    }
    s
}

fn sanitize_field(raw: &str) -> String {
    raw.chars()
        .map(|c| {
            if c == '\t' || c == '\n' || c == '\r' {
                ' '
            } else {
                c
            }
        })
        .collect()
}

fn main() -> io::Result<()> {
    let stdin = io::stdin();
    let stdout = io::stdout();
    let mut out = io::BufWriter::new(stdout.lock());

    for line_res in stdin.lock().lines() {
        let line = line_res?;
        if line.trim().is_empty() {
            continue;
        }
        let parts: Vec<&str> = line.split('\t').collect();
        match parts.as_slice() {
            // Validate an entire Flipper .ir file: F \t path
            ["F", path] => match std::fs::read(path) {
                Ok(bytes) => match ir_core::parse_flipper_ir(&bytes) {
                    Ok(signals) => {
                        writeln!(out, "FILE_OK\t{}\t{}", signals.len(), path)?;
                        for sig in signals {
                            if let Err(err) =
                                ir_core::validate_frame(sig.carrier_hz, &sig.timings_us)
                            {
                                writeln!(out, "SIG_ERR\t{}\t{err:?}", sanitize_field(&sig.name))?;
                            } else {
                                writeln!(
                                    out,
                                    "SIG_OK\t{}\t{}\t{}",
                                    sanitize_field(&sig.name),
                                    sig.carrier_hz,
                                    format_timings(&sig.timings_us)
                                )?;
                            }
                        }
                    }
                    Err(err) => writeln!(out, "FILE_ERR\t{err:?}\t{path}")?,
                },
                Err(e) => writeln!(
                    out,
                    "FILE_ERR\tIo({})\t{path}",
                    sanitize_field(&e.to_string())
                )?,
            },
            // Validate a single Flipper parsed block: M \t name \t protocol \t addr_hex \t cmd_hex
            ["M", name, proto, addr, cmd] => {
                let snippet = format!(
                    "Filetype: IR signals file\nVersion: 1\nname: {}\ntype: parsed\nprotocol: {proto}\naddress: {addr}\ncommand: {cmd}\n",
                    sanitize_field(name)
                );
                match ir_core::parse_flipper_ir(snippet.as_bytes()) {
                    Ok(sigs) if sigs.len() == 1 => {
                        let sig = &sigs[0];
                        match ir_core::validate_frame(sig.carrier_hz, &sig.timings_us) {
                            Ok(()) => writeln!(
                                out,
                                "OK\t{}\t{}",
                                sig.carrier_hz,
                                format_timings(&sig.timings_us)
                            )?,
                            Err(err) => writeln!(out, "ERR\t{err:?}")?,
                        }
                    }
                    Ok(_) => writeln!(out, "ERR\tEmptyProfile")?,
                    Err(err) => writeln!(out, "ERR\t{err:?}")?,
                }
            }
            // Validate a Pronto Hex payload: P \t pronto_hex
            ["P", pronto_hex] => match ir_core::encode_pronto_hex(pronto_hex) {
                Ok((hz, timings)) => {
                    writeln!(out, "OK\t{hz}\t{}", format_timings(&timings))?;
                }
                Err(err) => writeln!(out, "ERR\t{err:?}")?,
            },
            // Validate a raw microsecond frame: R \t carrier_hz \t comma_timings
            ["R", hz_str, csv_timings] => {
                let parsed_hz = hz_str.trim().parse::<i32>();
                let parsed_timings: Result<Vec<i32>, _> = csv_timings
                    .split(',')
                    .filter(|s| !s.is_empty())
                    .map(|s| s.trim().parse::<i32>())
                    .collect();
                match (parsed_hz, parsed_timings) {
                    (Ok(hz), Ok(timings)) => match ir_core::validate_frame(hz, &timings) {
                        Ok(()) => writeln!(out, "OK\t{hz}\t{}", format_timings(&timings))?,
                        Err(err) => writeln!(out, "ERR\t{err:?}")?,
                    },
                    _ => writeln!(out, "ERR\tInvalidTimingValue")?,
                }
            }
            _ => writeln!(out, "ERR\tInvalidCommand")?,
        }
    }
    out.flush()
}
