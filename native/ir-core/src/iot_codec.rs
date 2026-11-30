//! Pure Rust IoT wire framing (Tuya `0x000055AA` + IEEE 802.3 CRC-32)
//! and bounded trapezoidal energy verification. Zero external crates, safe Rust only.

pub const TUYA_55AA_PREFIX: u32 = 0x0000_55AA;
pub const TUYA_55AA_SUFFIX: u32 = 0x0000_AA55;
pub const MAX_TUYA_FRAME_BYTES: usize = 65_536;
pub const MIN_TUYA_55AA_FRAME_BYTES: usize = 24; // 16-byte header + 4-byte CRC + 4-byte suffix

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct TuyaFrameHeader {
    pub sequence: u32,
    pub command: u32,
    pub payload_offset: usize,
    pub payload_len: usize,
    pub return_code: u32,
    pub crc32: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TuyaFrameError {
    TooShort,
    TooLarge,
    InvalidPrefix,
    InvalidSuffix,
    LengthMismatch,
    CrcMismatch,
}

/// Computes standard IEEE 802.3 CRC-32 (polynomial `0xEDB88320` reflected).
#[must_use]
pub fn crc32_ieee(data: &[u8]) -> u32 {
    let mut crc = 0xFFFF_FFFF_u32;
    for &b in data {
        crc ^= u32::from(b);
        for _ in 0..8 {
            let mask = (crc & 1).wrapping_neg();
            crc = (crc >> 1) ^ (0xEDB8_8320 & mask);
        }
    }
    !crc
}

/// Validates a Tuya `0x000055AA` wire packet (v3.1/v3.3 CRC-32 layout).
/// Packet format: `[55AA:4][seq:4][cmd:4][len:4][ret_or_payload...][crc32:4][AA55:4]`
/// where `len` counts bytes from byte 16 through end of `[crc32 + suffix]`.
pub fn validate_tuya_55aa_frame(frame: &[u8]) -> Result<TuyaFrameHeader, TuyaFrameError> {
    if frame.len() < MIN_TUYA_55AA_FRAME_BYTES {
        return Err(TuyaFrameError::TooShort);
    }
    if frame.len() > MAX_TUYA_FRAME_BYTES {
        return Err(TuyaFrameError::TooLarge);
    }

    let prefix = u32::from_be_bytes([frame[0], frame[1], frame[2], frame[3]]);
    if prefix != TUYA_55AA_PREFIX {
        return Err(TuyaFrameError::InvalidPrefix);
    }

    let total = frame.len();
    let suffix = u32::from_be_bytes([
        frame[total - 4],
        frame[total - 3],
        frame[total - 2],
        frame[total - 1],
    ]);
    if suffix != TUYA_55AA_SUFFIX {
        return Err(TuyaFrameError::InvalidSuffix);
    }

    let sequence = u32::from_be_bytes([frame[4], frame[5], frame[6], frame[7]]);
    let command = u32::from_be_bytes([frame[8], frame[9], frame[10], frame[11]]);
    let declared_len = u32::from_be_bytes([frame[12], frame[13], frame[14], frame[15]]) as usize;
    if declared_len < 8 || 16usize.checked_add(declared_len) != Some(total) {
        return Err(TuyaFrameError::LengthMismatch);
    }

    let expected_crc = u32::from_be_bytes([
        frame[total - 8],
        frame[total - 7],
        frame[total - 6],
        frame[total - 5],
    ]);
    let computed_crc = crc32_ieee(&frame[..total - 8]);
    if expected_crc != computed_crc {
        return Err(TuyaFrameError::CrcMismatch);
    }

    // Response packets may start with a 4-byte return code (0 or status) when >= 28 bytes.
    let (return_code, payload_offset, payload_len) = if declared_len >= 12 {
        let rc = u32::from_be_bytes([frame[16], frame[17], frame[18], frame[19]]);
        (rc, 20, declared_len - 12)
    } else {
        (0, 16, declared_len - 8)
    };

    Ok(TuyaFrameHeader {
        sequence,
        command,
        payload_offset,
        payload_len,
        return_code,
        crc32: computed_crc,
    })
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct TrapezoidEnergyResult {
    /// Micro-Watt-hours (`1 Wh = 1_000_000 uWh`, `1 kWh = 1_000_000_000 uWh`).
    pub energy_uwh: u64,
    pub covered_seconds: i64,
    pub skipped_gap_count: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EnergyCalcError {
    LengthMismatch,
    InsufficientSamples,
    InvalidMaxGap,
    NonMonotonicTimestamp,
    NegativePower,
}

/// Integrates active power in deci-watts (`10 = 1.0 W`) using trapezoidal rule without
/// filling telemetry gaps wider than `max_gap_sec` with artificial zeros.
pub fn integrate_energy_wh_trapezoid(
    timestamps_sec: &[i64],
    watts_deci: &[i32],
    max_gap_sec: i64,
) -> Result<TrapezoidEnergyResult, EnergyCalcError> {
    if timestamps_sec.len() != watts_deci.len() {
        return Err(EnergyCalcError::LengthMismatch);
    }
    if timestamps_sec.len() < 2 {
        return Err(EnergyCalcError::InsufficientSamples);
    }
    if max_gap_sec <= 0 {
        return Err(EnergyCalcError::InvalidMaxGap);
    }
    for &w in watts_deci {
        if w < 0 {
            return Err(EnergyCalcError::NegativePower);
        }
    }

    // Exact sum of ((w_i + w_{i+1}) * dt) in deci-watt-seconds; 1 Wh = 36_000 deci-watt-seconds,
    // so energy_uwh = sum_dws * 1_000_000 / 36_000 = sum_dws * 250 / 9.
    let mut sum_deci_watt_sec: u128 = 0;
    let mut covered_seconds: i64 = 0;
    let mut skipped_gap_count: u32 = 0;

    for idx in 0..timestamps_sec.len() - 1 {
        let dt = timestamps_sec[idx + 1]
            .checked_sub(timestamps_sec[idx])
            .ok_or(EnergyCalcError::NonMonotonicTimestamp)?;
        if dt < 0 {
            return Err(EnergyCalcError::NonMonotonicTimestamp);
        }
        if dt == 0 {
            continue;
        }
        if dt > max_gap_sec {
            skipped_gap_count = skipped_gap_count.saturating_add(1);
            continue;
        }
        let w_sum = u128::from(watts_deci[idx] as u32) + u128::from(watts_deci[idx + 1] as u32);
        let half_step_sum = w_sum * (dt as u128);
        sum_deci_watt_sec = sum_deci_watt_sec.saturating_add(half_step_sum);
        covered_seconds = covered_seconds.saturating_add(dt);
    }

    // Average power is (w_i + w_{i+1}) / 2 deci-watts, so energy_dws = sum_deci_watt_sec / 2.
    // energy_uwh = (sum_deci_watt_sec * 125) / 9 rounded half-up.
    let energy_uwh = ((sum_deci_watt_sec.saturating_mul(125) + 4) / 9) as u64;
    Ok(TrapezoidEnergyResult {
        energy_uwh,
        covered_seconds,
        skipped_gap_count,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn build_tuya_packet(seq: u32, cmd: u32, ret_code: Option<u32>, payload: &[u8]) -> Vec<u8> {
        let body_len = payload.len() + if ret_code.is_some() { 4 } else { 0 };
        let declared_len = (body_len + 8) as u32;
        let mut out = Vec::with_capacity(16 + declared_len as usize);
        out.extend_from_slice(&TUYA_55AA_PREFIX.to_be_bytes());
        out.extend_from_slice(&seq.to_be_bytes());
        out.extend_from_slice(&cmd.to_be_bytes());
        out.extend_from_slice(&declared_len.to_be_bytes());
        if let Some(rc) = ret_code {
            out.extend_from_slice(&rc.to_be_bytes());
        }
        out.extend_from_slice(payload);
        let crc = crc32_ieee(&out);
        out.extend_from_slice(&crc.to_be_bytes());
        out.extend_from_slice(&TUYA_55AA_SUFFIX.to_be_bytes());
        out
    }

    #[test]
    fn crc32_matches_ieee_standard_vector() {
        assert_eq!(crc32_ieee(b"123456789"), 0xCBF4_3926);
    }

    #[test]
    fn validates_and_rejects_tuya_55aa_packets() {
        let pkt = build_tuya_packet(7, 0x0A, Some(0), br#"{"dps":{"1":true}}"#);
        let header = validate_tuya_55aa_frame(&pkt).expect("valid Tuya frame");
        assert_eq!(header.sequence, 7);
        assert_eq!(header.command, 0x0A);
        assert_eq!(header.return_code, 0);
        assert_eq!(
            &pkt[header.payload_offset..header.payload_offset + header.payload_len],
            br#"{"dps":{"1":true}}"#,
        );

        let mut bad_crc = pkt.clone();
        bad_crc[21] ^= 0xFF;
        assert_eq!(
            validate_tuya_55aa_frame(&bad_crc),
            Err(TuyaFrameError::CrcMismatch)
        );

        let mut bad_suffix = pkt;
        let n = bad_suffix.len();
        bad_suffix[n - 1] = 0x00;
        assert_eq!(
            validate_tuya_55aa_frame(&bad_suffix),
            Err(TuyaFrameError::InvalidSuffix)
        );
    }

    #[test]
    fn trapezoidal_energy_integration_handles_100w_1h_and_gaps() {
        // 7 samples 600s apart = 3600s at 100.0 W (1000 deci-W) -> 100 Wh = 100_000_000 uWh (0.100 kWh)
        let ts = [0, 600, 1200, 1800, 2400, 3000, 3600];
        let watts = [1000; 7];
        let res = integrate_energy_wh_trapezoid(&ts, &watts, 600).expect("valid energy series");
        assert_eq!(res.energy_uwh, 100_000_000);
        assert_eq!(res.covered_seconds, 3600);
        assert_eq!(res.skipped_gap_count, 0);

        // With a 900s telemetry gap (> max 600s), gap must be skipped, NOT interpolated.
        let gap_ts = [0, 600, 1500, 2100];
        let gap_w = [1000, 1000, 1000, 1000];
        let gap_res = integrate_energy_wh_trapezoid(&gap_ts, &gap_w, 600).expect("gap series");
        assert_eq!(gap_res.covered_seconds, 1200);
        assert_eq!(gap_res.skipped_gap_count, 1);
        assert_eq!(gap_res.energy_uwh, 33_333_333);
    }

    #[test]
    fn fuzz_tuya_55aa_never_panics() {
        let mut seed: u64 = 0x5EED_C0DE;
        let mut buf = [0_u8; 128];
        for _ in 0..512 {
            for b in &mut buf {
                seed = seed.wrapping_mul(6364136223846793005).wrapping_add(1);
                *b = (seed >> 24) as u8;
            }
            let len = ((seed >> 8) as usize) % buf.len();
            let _ = validate_tuya_55aa_frame(&buf[..len]);
        }
    }
}
