#![forbid(unsafe_code)]

pub mod iot_codec;

use std::collections::HashSet;

/// Version of the native IR contract consumed by the platform bridge.
pub const ABI_VERSION: i32 = 1;

pub const MAX_PROFILE_BYTES: usize = 65_536;
pub const MAX_SIGNALS: usize = 64;
pub const MAX_SIGNAL_NAME_LEN: usize = 64;
pub const MAX_TIMINGS: usize = 1_024;
pub const MAX_FRAME_DURATION_US: i64 = 1_999_999;
pub const NEC_CARRIER_HZ: i32 = 38_000;
pub const SONY_CARRIER_HZ: i32 = 40_000;
pub const PHILIPS_CARRIER_HZ: i32 = 36_000;
pub const MIN_RAW_CARRIER_HZ: i32 = 10_000;
pub const MAX_RAW_CARRIER_HZ: i32 = 1_000_000;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AcProtocol {
    Lg28,
    Coolix24,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AcMode {
    Cool,
    Heat,
    Dry,
    Auto,
    Fan,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AcFan {
    Auto,
    Low,
    Medium,
    High,
}

const NEC_PREAMBLE_MARK: i32 = 9_000;
const NEC_PREAMBLE_SPACE: i32 = 4_500;
const NEC_BIT_MARK: i32 = 560;
const NEC_BIT1_SPACE: i32 = 1_690;
const NEC_BIT0_SPACE: i32 = 560;
const NEC_STOP_MARK: i32 = 560;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DecodedSignal {
    pub name: String,
    pub carrier_hz: i32,
    pub timings_us: Vec<i32>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ParseError {
    EmptyInput,
    InputTooLarge,
    InvalidUtf8,
    InvalidHeader,
    EmptyProfile,
    TooManySignals,
    InvalidSignalName,
    DuplicateSignalName,
    DuplicateField,
    UnknownField,
    MissingField,
    UnsupportedProtocol,
    InvalidHexBytes,
    AddressOutOfRange,
    CommandOutOfRange,
    InvalidFrequency,
    InvalidDutyCycle,
    InvalidTimingsCount,
    InvalidTimingValue,
    FrameTooLong,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum SignalType {
    Parsed,
    Raw,
}

#[derive(Default)]
struct SignalBuilder<'a> {
    name: Option<&'a str>,
    signal_type: Option<SignalType>,
    protocol: Option<&'a str>,
    address: Option<&'a str>,
    command: Option<&'a str>,
    frequency: Option<&'a str>,
    duty_cycle: Option<&'a str>,
    data: Option<&'a str>,
}

pub fn encode_nec(address: u8, command: u8) -> [i32; 67] {
    encode_nec_bytes([address, !address, command, !command])
}

pub fn encode_nec_ext(address: u16, command: u16) -> [i32; 67] {
    let [addr_lo, addr_hi] = address.to_le_bytes();
    let [cmd_lo, cmd_hi] = command.to_le_bytes();
    encode_nec_bytes([addr_lo, addr_hi, cmd_lo, cmd_hi])
}

fn encode_nec_bytes(bytes: [u8; 4]) -> [i32; 67] {
    let mut timings = [0_i32; 67];
    timings[0] = NEC_PREAMBLE_MARK;
    timings[1] = NEC_PREAMBLE_SPACE;
    let mut index = 2;
    for byte in bytes {
        for bit in 0..8 {
            timings[index] = NEC_BIT_MARK;
            timings[index + 1] = if ((byte >> bit) & 1) == 1 {
                NEC_BIT1_SPACE
            } else {
                NEC_BIT0_SPACE
            };
            index += 2;
        }
    }
    timings[66] = NEC_STOP_MARK;
    timings
}

/// Samsung32: 4480/4480 preamble, LSB-first [addr, addr, cmd, !cmd], 560/1680/560 ticks.
pub fn encode_samsung32(address: u8, command: u8) -> [i32; 67] {
    encode_samsung32_pair(address, address, command)
}

fn encode_samsung32_pair(addr0: u8, addr1: u8, command: u8) -> [i32; 67] {
    let bytes = [addr0, addr1, command, !command];
    let mut timings = [0_i32; 67];
    timings[0] = 4_480;
    timings[1] = 4_480;
    let mut index = 2;
    for byte in bytes {
        for bit in 0..8 {
            timings[index] = 560;
            timings[index + 1] = if ((byte >> bit) & 1) == 1 { 1_680 } else { 560 };
            index += 2;
        }
    }
    timings[66] = 560;
    timings
}

/// Sony SIRC (12, 15, or 20 bits): 2400/600 preamble, 7-bit cmd LSB-first + addr [+ ext], 1200/600 vs 600/600.
pub fn encode_sirc(
    nbits: u8,
    command: u8,
    address: u8,
    extended: u8,
) -> Result<Vec<i32>, ParseError> {
    if command > 0x7F {
        return Err(ParseError::CommandOutOfRange);
    }
    let word: u32 = match nbits {
        12 => {
            if address > 0x1F {
                return Err(ParseError::AddressOutOfRange);
            }
            u32::from(command) | (u32::from(address) << 7)
        }
        15 => u32::from(command) | (u32::from(address) << 7),
        20 => {
            if address > 0x1F {
                return Err(ParseError::AddressOutOfRange);
            }
            u32::from(command) | (u32::from(address) << 7) | (u32::from(extended) << 12)
        }
        _ => return Err(ParseError::UnsupportedProtocol),
    };
    let mut timings = Vec::with_capacity(usize::from(nbits) * 2 + 1);
    timings.push(2_400);
    timings.push(600);
    for bit in 0..nbits {
        let mark = if ((word >> bit) & 1) == 1 { 1_200 } else { 600 };
        timings.push(mark);
        if bit + 1 < nbits {
            timings.push(600);
        }
    }
    Ok(timings)
}

fn push_manchester_level(levels: &mut Vec<(bool, i32)>, is_mark: bool, duration_us: i32) {
    if levels.is_empty() && !is_mark {
        return;
    }
    if let Some((prev_mark, prev_dur)) = levels.last_mut()
        && *prev_mark == is_mark
    {
        *prev_dur += duration_us;
        return;
    }
    levels.push((is_mark, duration_us));
}

fn finalize_manchester(mut levels: Vec<(bool, i32)>) -> Vec<i32> {
    while matches!(levels.last(), Some((false, _))) {
        levels.pop();
    }
    levels.into_iter().map(|(_, d)| d).collect()
}

/// Philips RC-5 / RC-5X (14-bit Manchester at 36 kHz, T=889 us).
pub fn encode_rc5(address: u8, command: u8, toggle: bool) -> Result<Vec<i32>, ParseError> {
    if address > 0x1F {
        return Err(ParseError::AddressOutOfRange);
    }
    if command > 0x7F {
        return Err(ParseError::CommandOutOfRange);
    }
    const T: i32 = 889;
    let field_bit = (command >> 6) & 1 == 0;
    let mut levels = Vec::with_capacity(32);
    // Start bit S1 = 1 (space, mark -> leading space skipped)
    push_manchester_level(&mut levels, false, T);
    push_manchester_level(&mut levels, true, T);
    // Field bit S2 (1 for commands <= 63, 0 for RC-5X commands >= 64)
    if field_bit {
        push_manchester_level(&mut levels, false, T);
        push_manchester_level(&mut levels, true, T);
    } else {
        push_manchester_level(&mut levels, true, T);
        push_manchester_level(&mut levels, false, T);
    }
    // Toggle bit + 5-bit address + 6-bit command (MSB-first)
    let data12 = (u16::from(u8::from(toggle)) << 11)
        | (u16::from(address & 0x1F) << 6)
        | u16::from(command & 0x3F);
    for shift in (0..12).rev() {
        if ((data12 >> shift) & 1) == 1 {
            push_manchester_level(&mut levels, false, T);
            push_manchester_level(&mut levels, true, T);
        } else {
            push_manchester_level(&mut levels, true, T);
            push_manchester_level(&mut levels, false, T);
        }
    }
    Ok(finalize_manchester(levels))
}

/// Philips RC-6 Mode 0 (20-bit + start bit at 36 kHz, T=444 us).
pub fn encode_rc6(address: u16, command: u8, toggle: bool) -> Result<Vec<i32>, ParseError> {
    if address > 0xFF {
        return Err(ParseError::AddressOutOfRange);
    }
    const T: i32 = 444;
    let mut levels = Vec::with_capacity(48);
    // Leader: 6T mark, 2T space
    levels.push((true, 6 * T));
    levels.push((false, 2 * T));
    // Start bit '1': mark(T), space(T)
    push_manchester_level(&mut levels, true, T);
    push_manchester_level(&mut levels, false, T);
    // Mode (3 bits = 0) + Toggle (1 bit, double-width trailer bit i==4) + 8-bit address + 8-bit command = 20 bits
    let payload: u32 =
        (u32::from(u8::from(toggle)) << 16) | (u32::from(address & 0xFF) << 8) | u32::from(command);
    for idx in 1_u8..=20 {
        let shift = 20 - idx;
        let bit_time = if idx == 4 { 2 * T } else { T };
        if ((payload >> shift) & 1) == 1 {
            push_manchester_level(&mut levels, true, bit_time);
            push_manchester_level(&mut levels, false, bit_time);
        } else {
            push_manchester_level(&mut levels, false, bit_time);
            push_manchester_level(&mut levels, true, bit_time);
        }
    }
    Ok(finalize_manchester(levels))
}

/// JVC 16-bit: 8400/4200 preamble, 8-bit addr + 8-bit cmd LSB-first, 525/1725/525 ticks.
pub fn encode_jvc(address: u8, command: u8) -> [i32; 35] {
    let mut timings = [0_i32; 35];
    timings[0] = 8_400;
    timings[1] = 4_200;
    let mut idx = 2;
    for byte in [address, command] {
        for bit in 0..8 {
            timings[idx] = 525;
            timings[idx + 1] = if ((byte >> bit) & 1) == 1 { 1_725 } else { 525 };
            idx += 2;
        }
    }
    timings[34] = 525;
    timings
}

/// LG AC 28-bit packet word (bits 20..27 = 0x88, power, mode, temp-15, fan, 4-bit nibble checksum).
pub fn encode_lg_ac_word(
    power: bool,
    temp_c: u8,
    mode: AcMode,
    fan: AcFan,
    _swing: bool,
) -> Result<u32, ParseError> {
    if !(16..=30).contains(&temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    if !power {
        return Ok(0x88C_0051);
    }
    let mode_bits: u32 = match mode {
        AcMode::Cool => 0,
        AcMode::Dry => 1,
        AcMode::Fan => 2,
        AcMode::Auto => 3,
        AcMode::Heat => 4,
    };
    let fan_bits: u32 = match fan {
        AcFan::Low => 1,
        AcFan::Medium => 2,
        AcFan::High => 4,
        AcFan::Auto => 5,
    };
    let temp_bits = u32::from(temp_c - 15);
    let command16 = (mode_bits << 8) | (temp_bits << 4) | fan_bits;
    let sum = ((command16 >> 12)
        + ((command16 >> 8) & 0xF)
        + ((command16 >> 4) & 0xF)
        + (command16 & 0xF))
        & 0xF;
    Ok((0x88_u32 << 20) | (command16 << 4) | sum)
}

fn encode_lg_28_timings(word: u32) -> Vec<i32> {
    let mut timings = Vec::with_capacity(59);
    timings.push(8_500);
    timings.push(4_250);
    for shift in (0..28).rev() {
        timings.push(550);
        timings.push(if ((word >> shift) & 1) == 1 {
            1_600
        } else {
            550
        });
    }
    timings.push(550);
    timings
}

/// Coolix AC 24-bit packet word (sent MSB-first per byte with complementary byte).
pub fn encode_coolix_ac_word(
    power: bool,
    temp_c: u8,
    mode: AcMode,
    fan: AcFan,
    _swing: bool,
) -> Result<u32, ParseError> {
    const TEMP_MAP: [u32; 14] = [
        0b0000, 0b0001, 0b0011, 0b0010, 0b0110, 0b0111, 0b0101, 0b0100, 0b1100, 0b1101, 0b1001,
        0b1000, 0b1010, 0b1011,
    ];
    if !(17..=30).contains(&temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    if !power {
        return Ok(0xB2_7BE0);
    }
    let (mode_bits, temp_bits, is_auto_or_dry) = match mode {
        AcMode::Cool => (0b00_u32, TEMP_MAP[usize::from(temp_c - 17)], false),
        AcMode::Dry => (0b01_u32, TEMP_MAP[usize::from(temp_c - 17)], true),
        AcMode::Auto => (0b10_u32, TEMP_MAP[usize::from(temp_c - 17)], true),
        AcMode::Heat => (0b11_u32, TEMP_MAP[usize::from(temp_c - 17)], false),
        AcMode::Fan => (0b01_u32, 0b1110_u32, false),
    };
    let fan_bits: u32 = match fan {
        AcFan::Auto => {
            if is_auto_or_dry {
                0b000
            } else {
                0b101
            }
        }
        AcFan::Low => 0b100,
        AcFan::Medium => 0b010,
        AcFan::High => 0b001,
    };
    let byte2 = 0xB2_u32;
    let byte1 = (fan_bits << 5) | 0b0001_1111;
    let byte0 = (temp_bits << 4) | (mode_bits << 2);
    Ok((byte2 << 16) | (byte1 << 8) | byte0)
}

fn encode_coolix_24_timings(word: u32) -> Vec<i32> {
    let mut timings = Vec::with_capacity(99);
    timings.push(4_692);
    timings.push(4_416);
    for shift in [16_u32, 8, 0] {
        let b = ((word >> shift) & 0xFF) as u8;
        for byte in [b, b ^ 0xFF] {
            for bit in (0..8).rev() {
                timings.push(552);
                timings.push(if ((byte >> bit) & 1) == 1 { 1_656 } else { 552 });
            }
        }
    }
    timings.push(552);
    timings
}

/// Packs a single manual signal `[carrier_hz, timings_len, ...timings_us]` after validation.
pub fn encode_manual_packed(
    protocol_id: i32,
    carrier_hz: i32,
    address: i32,
    command: i32,
    raw_timings: &[i32],
) -> Result<Vec<i32>, ParseError> {
    let (default_freq, timings): (i32, Vec<i32>) = match protocol_id {
        0 => {
            let a = u8::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (NEC_CARRIER_HZ, encode_nec(a, c).to_vec())
        }
        1 => {
            let a = u16::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u16::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (NEC_CARRIER_HZ, encode_nec_ext(a, c).to_vec())
        }
        2 => {
            let a = u8::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (NEC_CARRIER_HZ, encode_samsung32(a, c).to_vec())
        }
        3 => {
            let a = u8::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (SONY_CARRIER_HZ, encode_sirc(12, c, a, 0)?)
        }
        4 => {
            let a = u8::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (SONY_CARRIER_HZ, encode_sirc(15, c, a, 0)?)
        }
        5 => {
            let a16 = u16::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            let a = (a16 & 0xFF) as u8;
            let ext = ((a16 >> 8) & 0xFF) as u8;
            (SONY_CARRIER_HZ, encode_sirc(20, c, a, ext)?)
        }
        6 => {
            let a = u8::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (PHILIPS_CARRIER_HZ, encode_rc5(a, c, false)?)
        }
        7 => {
            let a = u16::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (PHILIPS_CARRIER_HZ, encode_rc6(a, c, false)?)
        }
        8 => {
            let a = u8::try_from(address).map_err(|_| ParseError::AddressOutOfRange)?;
            let c = u8::try_from(command).map_err(|_| ParseError::CommandOutOfRange)?;
            (NEC_CARRIER_HZ, encode_jvc(a, c).to_vec())
        }
        9 => {
            if !(MIN_RAW_CARRIER_HZ..=MAX_RAW_CARRIER_HZ).contains(&carrier_hz) {
                return Err(ParseError::InvalidFrequency);
            }
            (carrier_hz, raw_timings.to_vec())
        }
        _ => return Err(ParseError::UnsupportedProtocol),
    };
    let effective_carrier = if carrier_hz > 0 {
        if !(MIN_RAW_CARRIER_HZ..=MAX_RAW_CARRIER_HZ).contains(&carrier_hz) {
            return Err(ParseError::InvalidFrequency);
        }
        carrier_hz
    } else {
        default_freq
    };
    validate_frame(effective_carrier, &timings)?;
    let mut packed = Vec::with_capacity(2 + timings.len());
    packed.push(effective_carrier);
    packed.push(timings.len() as i32);
    packed.extend_from_slice(&timings);
    Ok(packed)
}

/// Packs AC full state `[carrier_hz, packet_word, timings_len, ...timings_us]`.
pub fn encode_ac_state_packed(
    protocol_id: i32,
    power: bool,
    temp_c: i32,
    mode_id: i32,
    fan_id: i32,
    swing: bool,
) -> Result<Vec<i32>, ParseError> {
    let protocol = match protocol_id {
        0 => AcProtocol::Lg28,
        1 => AcProtocol::Coolix24,
        _ => return Err(ParseError::UnsupportedProtocol),
    };
    let temp_u8 = u8::try_from(temp_c).map_err(|_| ParseError::CommandOutOfRange)?;
    let mode = match mode_id {
        0 => AcMode::Cool,
        1 => AcMode::Heat,
        2 => AcMode::Dry,
        3 => AcMode::Auto,
        4 => AcMode::Fan,
        _ => return Err(ParseError::CommandOutOfRange),
    };
    let fan = match fan_id {
        0 => AcFan::Auto,
        1 => AcFan::Low,
        2 => AcFan::Medium,
        3 => AcFan::High,
        _ => return Err(ParseError::CommandOutOfRange),
    };
    let (word, timings) = match protocol {
        AcProtocol::Lg28 => {
            let w = encode_lg_ac_word(power, temp_u8, mode, fan, swing)?;
            (w, encode_lg_28_timings(w))
        }
        AcProtocol::Coolix24 => {
            let w = encode_coolix_ac_word(power, temp_u8, mode, fan, swing)?;
            (w, encode_coolix_24_timings(w))
        }
    };
    validate_frame(NEC_CARRIER_HZ, &timings)?;
    let mut packed = Vec::with_capacity(3 + timings.len());
    packed.push(NEC_CARRIER_HZ);
    packed.push(word as i32);
    packed.push(timings.len() as i32);
    packed.extend_from_slice(&timings);
    Ok(packed)
}

pub fn parse_flipper_ir(bytes: &[u8]) -> Result<Vec<DecodedSignal>, ParseError> {
    if bytes.is_empty() {
        return Err(ParseError::EmptyInput);
    }
    if bytes.len() > MAX_PROFILE_BYTES {
        return Err(ParseError::InputTooLarge);
    }
    let text = std::str::from_utf8(bytes).map_err(|_| ParseError::InvalidUtf8)?;

    let mut lines = text
        .lines()
        .map(|line| line.strip_suffix('\r').unwrap_or(line))
        .filter(|line| {
            let trimmed = line.trim();
            !trimmed.is_empty() && !trimmed.starts_with('#')
        });

    let filetype = lines.next().ok_or(ParseError::InvalidHeader)?;
    let version = lines.next().ok_or(ParseError::InvalidHeader)?;
    if filetype != "Filetype: IR signals file" || version != "Version: 1" {
        return Err(ParseError::InvalidHeader);
    }

    let mut signals = Vec::new();
    let mut seen_names = HashSet::new();
    let mut current: Option<SignalBuilder<'_>> = None;

    for line in lines {
        let (raw_key, raw_value) = line.split_once(':').ok_or(ParseError::InvalidHeader)?;
        let key = raw_key.trim();
        let value = raw_value.strip_prefix(' ').unwrap_or(raw_value);
        if key == "name" {
            if let Some(builder) = current.take() {
                push_signal(builder, &mut seen_names, &mut signals)?;
            }
            let next = SignalBuilder {
                name: Some(value),
                ..Default::default()
            };
            current = Some(next);
            continue;
        }

        let builder = current.as_mut().ok_or(ParseError::MissingField)?;
        match key {
            "type" => {
                if builder.signal_type.is_some() {
                    return Err(ParseError::DuplicateField);
                }
                builder.signal_type = Some(match value {
                    "parsed" => SignalType::Parsed,
                    "raw" => SignalType::Raw,
                    _ => return Err(ParseError::UnsupportedProtocol),
                });
            }
            "protocol" => set_once(&mut builder.protocol, value)?,
            "address" => set_once(&mut builder.address, value)?,
            "command" => set_once(&mut builder.command, value)?,
            "frequency" => set_once(&mut builder.frequency, value)?,
            "duty_cycle" => set_once(&mut builder.duty_cycle, value)?,
            "data" => set_once(&mut builder.data, value)?,
            _ => return Err(ParseError::UnknownField),
        }
    }

    if let Some(builder) = current.take() {
        push_signal(builder, &mut seen_names, &mut signals)?;
    }

    if signals.is_empty() {
        return Err(ParseError::EmptyProfile);
    }

    Ok(signals)
}

fn set_once<'a>(slot: &mut Option<&'a str>, value: &'a str) -> Result<(), ParseError> {
    if slot.is_some() {
        return Err(ParseError::DuplicateField);
    }
    *slot = Some(value);
    Ok(())
}

fn push_signal(
    builder: SignalBuilder<'_>,
    seen_names: &mut HashSet<String>,
    signals: &mut Vec<DecodedSignal>,
) -> Result<(), ParseError> {
    if signals.len() >= MAX_SIGNALS {
        return Err(ParseError::TooManySignals);
    }
    let name = builder.name.ok_or(ParseError::MissingField)?;
    validate_signal_name(name)?;
    let normalized = name.to_ascii_lowercase();
    if !seen_names.insert(normalized) {
        return Err(ParseError::DuplicateSignalName);
    }

    let decoded = match builder.signal_type.ok_or(ParseError::MissingField)? {
        SignalType::Parsed => build_parsed_signal(name, builder)?,
        SignalType::Raw => build_raw_signal(name, builder)?,
    };
    validate_frame(decoded.carrier_hz, &decoded.timings_us)?;
    signals.push(decoded);
    Ok(())
}

fn validate_signal_name(name: &str) -> Result<(), ParseError> {
    if name.is_empty() || name.len() > MAX_SIGNAL_NAME_LEN || name.trim() != name {
        return Err(ParseError::InvalidSignalName);
    }
    if !name.bytes().all(|b| b == b' ' || b.is_ascii_graphic()) {
        return Err(ParseError::InvalidSignalName);
    }
    Ok(())
}

fn build_parsed_signal(
    name: &str,
    builder: SignalBuilder<'_>,
) -> Result<DecodedSignal, ParseError> {
    if builder.frequency.is_some() || builder.duty_cycle.is_some() || builder.data.is_some() {
        return Err(ParseError::UnknownField);
    }
    let protocol = builder.protocol.ok_or(ParseError::MissingField)?;
    let addr_bytes = parse_hex4(builder.address.ok_or(ParseError::MissingField)?)?;
    let cmd_bytes = parse_hex4(builder.command.ok_or(ParseError::MissingField)?)?;

    let (carrier_hz, timings_us): (i32, Vec<i32>) = match protocol {
        "NEC" => {
            if addr_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            if cmd_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::CommandOutOfRange);
            }
            (
                NEC_CARRIER_HZ,
                encode_nec(addr_bytes[0], cmd_bytes[0]).to_vec(),
            )
        }
        "NECext" => {
            if addr_bytes[2..4] != [0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            if cmd_bytes[2..4] != [0, 0] {
                return Err(ParseError::CommandOutOfRange);
            }
            let address = u16::from_le_bytes([addr_bytes[0], addr_bytes[1]]);
            let command = u16::from_le_bytes([cmd_bytes[0], cmd_bytes[1]]);
            (NEC_CARRIER_HZ, encode_nec_ext(address, command).to_vec())
        }
        "Samsung32" => {
            if addr_bytes[2..4] != [0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            if cmd_bytes[2..4] != [0, 0] {
                return Err(ParseError::CommandOutOfRange);
            }
            let addr1 = if addr_bytes[1] != 0 {
                addr_bytes[1]
            } else {
                addr_bytes[0]
            };
            (
                NEC_CARRIER_HZ,
                encode_samsung32_pair(addr_bytes[0], addr1, cmd_bytes[0]).to_vec(),
            )
        }
        "SIRC" => {
            if addr_bytes[1..4] != [0, 0, 0] || cmd_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            (
                SONY_CARRIER_HZ,
                encode_sirc(12, cmd_bytes[0], addr_bytes[0], 0)?,
            )
        }
        "SIRC15" => {
            if addr_bytes[1..4] != [0, 0, 0] || cmd_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            (
                SONY_CARRIER_HZ,
                encode_sirc(15, cmd_bytes[0], addr_bytes[0], 0)?,
            )
        }
        "SIRC20" => {
            if addr_bytes[2..4] != [0, 0] || cmd_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            (
                SONY_CARRIER_HZ,
                encode_sirc(20, cmd_bytes[0], addr_bytes[0], addr_bytes[1])?,
            )
        }
        "RC5" => {
            if addr_bytes[1..4] != [0, 0, 0] || cmd_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            (
                PHILIPS_CARRIER_HZ,
                encode_rc5(addr_bytes[0], cmd_bytes[0], false)?,
            )
        }
        "RC6" => {
            if addr_bytes[2..4] != [0, 0] || cmd_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            let address = u16::from_le_bytes([addr_bytes[0], addr_bytes[1]]);
            (
                PHILIPS_CARRIER_HZ,
                encode_rc6(address, cmd_bytes[0], false)?,
            )
        }
        "JVC" => {
            if addr_bytes[1..4] != [0, 0, 0] || cmd_bytes[1..4] != [0, 0, 0] {
                return Err(ParseError::AddressOutOfRange);
            }
            (
                NEC_CARRIER_HZ,
                encode_jvc(addr_bytes[0], cmd_bytes[0]).to_vec(),
            )
        }
        _ => return Err(ParseError::UnsupportedProtocol),
    };

    Ok(DecodedSignal {
        name: name.to_owned(),
        carrier_hz,
        timings_us,
    })
}

fn build_raw_signal(name: &str, builder: SignalBuilder<'_>) -> Result<DecodedSignal, ParseError> {
    if builder.protocol.is_some() || builder.address.is_some() || builder.command.is_some() {
        return Err(ParseError::UnknownField);
    }
    let freq_str = builder.frequency.ok_or(ParseError::MissingField)?;
    let duty_str = builder.duty_cycle.ok_or(ParseError::MissingField)?;
    let data_str = builder.data.ok_or(ParseError::MissingField)?;

    let frequency = freq_str
        .trim()
        .parse::<i32>()
        .map_err(|_| ParseError::InvalidFrequency)?;
    if !(MIN_RAW_CARRIER_HZ..=MAX_RAW_CARRIER_HZ).contains(&frequency) {
        return Err(ParseError::InvalidFrequency);
    }

    let duty = duty_str
        .trim()
        .parse::<f64>()
        .map_err(|_| ParseError::InvalidDutyCycle)?;
    if !duty.is_finite() || duty <= 0.0 || duty > 1.0 {
        return Err(ParseError::InvalidDutyCycle);
    }

    let mut timings = Vec::new();
    for token in data_str.split_ascii_whitespace() {
        if timings.len() >= MAX_TIMINGS {
            return Err(ParseError::InvalidTimingsCount);
        }
        let us = token
            .parse::<i32>()
            .map_err(|_| ParseError::InvalidTimingValue)?;
        if us <= 0 {
            return Err(ParseError::InvalidTimingValue);
        }
        timings.push(us);
    }
    if timings.is_empty() {
        return Err(ParseError::InvalidTimingsCount);
    }

    Ok(DecodedSignal {
        name: name.to_owned(),
        carrier_hz: frequency,
        timings_us: timings,
    })
}

fn parse_hex4(raw: &str) -> Result<[u8; 4], ParseError> {
    let mut tokens = raw.split_ascii_whitespace();
    let mut out = [0_u8; 4];
    for slot in &mut out {
        let token = tokens.next().ok_or(ParseError::InvalidHexBytes)?;
        if token.len() != 2 {
            return Err(ParseError::InvalidHexBytes);
        }
        *slot = u8::from_str_radix(token, 16).map_err(|_| ParseError::InvalidHexBytes)?;
    }
    if tokens.next().is_some() {
        return Err(ParseError::InvalidHexBytes);
    }
    Ok(out)
}

fn validate_frame(carrier_hz: i32, timings_us: &[i32]) -> Result<(), ParseError> {
    if !(1..=MAX_RAW_CARRIER_HZ).contains(&carrier_hz) {
        return Err(ParseError::InvalidFrequency);
    }
    if timings_us.is_empty() || timings_us.len() > MAX_TIMINGS {
        return Err(ParseError::InvalidTimingsCount);
    }
    let mut total_us: i64 = 0;
    for &us in timings_us {
        if us <= 0 {
            return Err(ParseError::InvalidTimingValue);
        }
        total_us = total_us
            .checked_add(i64::from(us))
            .ok_or(ParseError::FrameTooLong)?;
        if total_us > MAX_FRAME_DURATION_US {
            return Err(ParseError::FrameTooLong);
        }
    }
    Ok(())
}

pub fn pack_signals(signals: &[DecodedSignal]) -> Result<Vec<i32>, ParseError> {
    if signals.is_empty() {
        return Err(ParseError::EmptyProfile);
    }
    if signals.len() > MAX_SIGNALS {
        return Err(ParseError::TooManySignals);
    }
    let mut seen_names = HashSet::new();
    let mut out = Vec::new();
    out.push(signals.len() as i32);
    for signal in signals {
        validate_signal_name(&signal.name)?;
        if !seen_names.insert(signal.name.to_ascii_lowercase()) {
            return Err(ParseError::DuplicateSignalName);
        }
        validate_frame(signal.carrier_hz, &signal.timings_us)?;
        out.push(signal.carrier_hz);
        out.push(signal.name.len() as i32);
        out.extend(signal.name.bytes().map(i32::from));
        out.push(signal.timings_us.len() as i32);
        out.extend_from_slice(&signal.timings_us);
    }
    Ok(out)
}

pub fn decode_flipper_ir_packed(bytes: &[u8]) -> Result<Vec<i32>, ParseError> {
    let signals = parse_flipper_ir(bytes)?;
    pack_signals(&signals)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn nec_zero_frame_matches_flipper_golden_vector() {
        let frame = encode_nec(0x00, 0x00);
        assert_eq!(frame.len(), 67);
        assert_eq!(frame[0], 9_000);
        assert_eq!(frame[1], 4_500);
        // Byte 0 = 0x00 -> 8x bit0 (560, 560)
        for &pair in frame[2..18].as_chunks::<2>().0 {
            assert_eq!(pair, [560, 560]);
        }
        // Byte 1 = 0xFF -> 8x bit1 (560, 1690)
        for &pair in frame[18..34].as_chunks::<2>().0 {
            assert_eq!(pair, [560, 1_690]);
        }
        // Byte 2 = 0x00 -> 8x bit0 (560, 560)
        for &pair in frame[34..50].as_chunks::<2>().0 {
            assert_eq!(pair, [560, 560]);
        }
        // Byte 3 = 0xFF -> 8x bit1 (560, 1690)
        for &pair in frame[50..66].as_chunks::<2>().0 {
            assert_eq!(pair, [560, 1_690]);
        }
        assert_eq!(frame[66], 560);
        let sum: i64 = frame.iter().map(|&v| i64::from(v)).sum();
        assert_eq!(sum, 67_980);
    }

    #[test]
    fn necext_lsb_first_encoding_matches_continental_edison_power() {
        // Continental Edison Power: address 00 7F 00 00, command 15 EA 00 00
        let frame = encode_nec_ext(0x7F00, 0xEA15);
        assert_eq!(frame[0..2], [9_000, 4_500]);
        // First byte 0x00 -> 8 zeros
        assert_eq!(&frame[2..18], &[560; 16]);
        // Second byte 0x7F (0b0111_1111, bit 7 = 0, bits 0..6 = 1)
        for bit in 0..7 {
            assert_eq!(&frame[18 + bit * 2..20 + bit * 2], &[560, 1_690]);
        }
        assert_eq!(&frame[32..34], &[560, 560]);
        // Third byte 0x15 (0b0001_0101 -> bits 0,2,4 = 1)
        let cmd_lo_bits: Vec<i32> = frame[34..50]
            .as_chunks::<2>()
            .0
            .iter()
            .map(|c| c[1])
            .collect();
        assert_eq!(
            cmd_lo_bits,
            vec![1_690, 560, 1_690, 560, 1_690, 560, 560, 560]
        );
        // Fourth byte 0xEA = ~0x15 -> complementary spaces
        let cmd_hi_bits: Vec<i32> = frame[50..66]
            .as_chunks::<2>()
            .0
            .iter()
            .map(|c| c[1])
            .collect();
        assert_eq!(
            cmd_hi_bits,
            vec![560, 1_690, 560, 1_690, 560, 1_690, 1_690, 1_690]
        );
        assert_eq!(frame[66], 560);
    }

    #[test]
    fn parses_both_bundled_tv_profiles_end_to_end() {
        let ce = include_bytes!(
            "../../../app/src/main/assets/ir/tv/continental-edison-celd55sqldv24b6.ir"
        );
        let ce_signals = parse_flipper_ir(ce).expect("Continental Edison profile must parse");
        assert_eq!(ce_signals.len(), 24);
        assert_eq!(ce_signals[0].name, "Power");
        assert_eq!(ce_signals[0].carrier_hz, 38_000);
        assert_eq!(ce_signals[0].timings_us, encode_nec_ext(0x7F00, 0xEA15));

        let sanyo = include_bytes!("../../../app/src/main/assets/ir/tv/sanyo-ds32224.ir");
        let sanyo_signals = parse_flipper_ir(sanyo).expect("Sanyo profile must parse");
        assert_eq!(sanyo_signals.len(), 24);
        assert_eq!(sanyo_signals[0].name, "Power");
        assert_eq!(sanyo_signals[0].carrier_hz, 38_000);
        assert_eq!(sanyo_signals[0].timings_us, encode_nec(0x38, 0x12));

        assert!(decode_flipper_ir_packed(ce).is_ok());
        assert!(decode_flipper_ir_packed(sanyo).is_ok());
    }

    #[test]
    fn parses_valid_flipper_raw_record() {
        let raw = b"Filetype: IR signals file\nVersion: 1\nname: Power\ntype: raw\nfrequency: 38000\nduty_cycle: 0.330000\ndata: 9000 4500 560 560 560\n";
        let signals = parse_flipper_ir(raw).expect("valid raw record");
        assert_eq!(signals.len(), 1);
        assert_eq!(signals[0].carrier_hz, 38_000);
        assert_eq!(signals[0].timings_us, vec![9_000, 4_500, 560, 560, 560]);
    }

    #[test]
    fn rejects_malformed_and_out_of_bounds_profiles() {
        assert_eq!(parse_flipper_ir(b""), Err(ParseError::EmptyInput));
        assert_eq!(
            parse_flipper_ir(&vec![b'a'; MAX_PROFILE_BYTES + 1]),
            Err(ParseError::InputTooLarge)
        );
        assert_eq!(
            parse_flipper_ir(&[0xFF, 0xFE]),
            Err(ParseError::InvalidUtf8)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: Wrong\nVersion: 1\nname: Power\ntype: parsed\nprotocol: NEC\naddress: 00 00 00 00\ncommand: 00 00 00 00\n"),
            Err(ParseError::InvalidHeader)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 2\nname: Power\ntype: parsed\nprotocol: NEC\naddress: 00 00 00 00\ncommand: 00 00 00 00\n"),
            Err(ParseError::InvalidHeader)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\n"),
            Err(ParseError::EmptyProfile)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\nname: Power\ntype: parsed\nprotocol: UnknownProto\naddress: 07 00 00 00\ncommand: 02 00 00 00\n"),
            Err(ParseError::UnsupportedProtocol)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\nname: Power\ntype: parsed\nprotocol: NEC\naddress: 38 01 00 00\ncommand: 12 00 00 00\n"),
            Err(ParseError::AddressOutOfRange)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\nname: Power\ntype: parsed\nprotocol: NEC\naddress: 38 00 00 00\ncommand: 12 00 00 00\nname: power\ntype: parsed\nprotocol: NEC\naddress: 38 00 00 00\ncommand: 13 00 00 00\n"),
            Err(ParseError::DuplicateSignalName)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\nname:  Power\ntype: raw\nfrequency: 38000\nduty_cycle: 0.33\ndata: 560\n"),
            Err(ParseError::InvalidSignalName)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\nname: Power\ntype: raw\nfrequency: 1000001\nduty_cycle: 0.33\ndata: 560\n"),
            Err(ParseError::InvalidFrequency)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\nname: Power\ntype: raw\nfrequency: 38000\nduty_cycle: 0.33\ndata: 2000000\n"),
            Err(ParseError::FrameTooLong)
        );
        assert_eq!(
            parse_flipper_ir(b"Filetype: IR signals file\nVersion: 1\nname: Power\ntype: raw\nfrequency: 38000\nduty_cycle: 0.33\ndata: 500 0\n"),
            Err(ParseError::InvalidTimingValue)
        );
    }

    #[test]
    fn enforces_max_signals_and_max_timings_bounds() {
        let mut too_many_signals = String::from("Filetype: IR signals file\nVersion: 1\n");
        for i in 0..=MAX_SIGNALS {
            too_many_signals.push_str(&format!(
                "name: Key{i}\ntype: parsed\nprotocol: NEC\naddress: 00 00 00 00\ncommand: {:02X} 00 00 00\n",
                i % 255
            ));
        }
        assert_eq!(
            parse_flipper_ir(too_many_signals.as_bytes()),
            Err(ParseError::TooManySignals)
        );

        let too_many_timings = format!(
            "Filetype: IR signals file\nVersion: 1\nname: Power\ntype: raw\nfrequency: 38000\nduty_cycle: 0.33\ndata: {}\n",
            vec!["10"; MAX_TIMINGS + 1].join(" ")
        );
        assert_eq!(
            parse_flipper_ir(too_many_timings.as_bytes()),
            Err(ParseError::InvalidTimingsCount)
        );
    }

    #[test]
    fn deterministic_fuzz_never_panics_on_arbitrary_bytes() {
        let mut seed = 0x9E37_79B9_7F4A_7C15_u64;
        for len in [0_usize, 1, 16, 128, 1024, MAX_PROFILE_BYTES] {
            let mut buf = vec![0_u8; len];
            for byte in &mut buf {
                seed ^= seed << 13;
                seed ^= seed >> 7;
                seed ^= seed << 17;
                *byte = (seed & 0xFF) as u8;
            }
            let _ = decode_flipper_ir_packed(&buf);
        }
    }

    #[test]
    fn encodes_samsung32_sirc_rc5_rc6_jvc_golden_vectors() {
        let samsung = encode_samsung32(0x07, 0x02);
        assert_eq!(samsung.len(), 67);
        assert_eq!(samsung[0..2], [4_480, 4_480]);
        assert_eq!(samsung[66], 560);

        let sony12 = encode_sirc(12, 0x15, 0x01, 0).expect("SIRC 12-bit");
        assert_eq!(sony12.len(), 25);
        assert_eq!(sony12[0..2], [2_400, 600]);
        // Command 0x15 = 0b0010101 -> bit 0 is 1 (1200, 600), bit 1 is 0 (600, 600)
        assert_eq!(sony12[2..6], [1_200, 600, 600, 600]);

        let sony15 = encode_sirc(15, 0x7C, 0x1A, 0).expect("SIRC 15-bit");
        assert_eq!(sony15.len(), 31);

        let sony20 = encode_sirc(20, 0x15, 0x01, 0x05).expect("SIRC 20-bit");
        assert_eq!(sony20.len(), 41);

        let rc5 = encode_rc5(0x10, 0x0C, false).expect("RC5 valid");
        assert!(!rc5.is_empty());
        assert_eq!(rc5.len() % 2, 1);

        let rc6 = encode_rc6(0x00, 0x0C, false).expect("RC6 valid");
        assert!(!rc6.is_empty());
        assert_eq!(rc6.len() % 2, 1);

        let jvc = encode_jvc(0x01, 0x02);
        assert_eq!(jvc.len(), 35);
        assert_eq!(jvc[0..2], [8_400, 4_200]);
        assert_eq!(jvc[34], 525);
    }

    #[test]
    fn encodes_lg_ac_28bit_and_coolix_ac_24bit_with_checksums_and_bounds() {
        let lg_off =
            encode_lg_ac_word(false, 24, AcMode::Cool, AcFan::Auto, false).expect("LG OFF");
        assert_eq!(lg_off, 0x88C_0051);

        // On, Cool (0), 24C (Temp = 9), Fan Medium (2) -> command16 = 0x0092, sum = 0+0+9+2 = B
        let lg_cool24 =
            encode_lg_ac_word(true, 24, AcMode::Cool, AcFan::Medium, false).expect("LG 24C");
        assert_eq!(lg_cool24, 0x880_092B);

        // Out-of-range temperatures must fail deterministically
        assert!(encode_lg_ac_word(true, 15, AcMode::Cool, AcFan::Auto, false).is_err());
        assert!(encode_lg_ac_word(true, 31, AcMode::Cool, AcFan::Auto, false).is_err());

        let coolix_off =
            encode_coolix_ac_word(false, 25, AcMode::Auto, AcFan::Auto, false).expect("Coolix OFF");
        assert_eq!(coolix_off, 0xB2_7BE0);

        let coolix_def = encode_coolix_ac_word(true, 25, AcMode::Auto, AcFan::Auto, false)
            .expect("Coolix default");
        assert_eq!(coolix_def, 0xB2_1FC8);

        assert!(encode_coolix_ac_word(true, 16, AcMode::Cool, AcFan::Auto, false).is_err());
        assert!(encode_coolix_ac_word(true, 31, AcMode::Cool, AcFan::Auto, false).is_err());

        let packed_ac = encode_ac_state_packed(0, true, 24, 0, 2, false).expect("packed LG AC");
        assert_eq!(packed_ac[0], 38_000);
        assert_eq!(packed_ac[1], 0x880_092B_u32 as i32);
        assert_eq!(packed_ac[2], 59);
    }

    #[test]
    fn parses_all_sprint03_multi_category_flipper_ir_assets() {
        let assets: &[(&str, &[u8])] = &[
            (
                "samsung-tv",
                include_bytes!("../../../core/remote/src/main/assets/ir/tv/samsung-tv.ir"),
            ),
            (
                "sony-tv",
                include_bytes!("../../../core/remote/src/main/assets/ir/tv/sony-tv.ir"),
            ),
            (
                "fan-acoolir",
                include_bytes!("../../../core/remote/src/main/assets/ir/fan/acoolir-ac-018.ir"),
            ),
            (
                "proj-anker",
                include_bytes!(
                    "../../../core/remote/src/main/assets/ir/projector/anker-nebula-mars-lite.ir"
                ),
            ),
            (
                "stb-arris",
                include_bytes!("../../../core/remote/src/main/assets/ir/stb/arris-vip-2952-v2.ir"),
            ),
            (
                "dvd-brandt",
                include_bytes!("../../../core/remote/src/main/assets/ir/dvd/brandt-dvdp-7r.ir"),
            ),
            (
                "avr-asr",
                include_bytes!("../../../core/remote/src/main/assets/ir/avr/asr-emitter1hd.ir"),
            ),
            (
                "soundbar-amazon",
                include_bytes!(
                    "../../../core/remote/src/main/assets/ir/soundbar/amazon-firetv-evg487.ir"
                ),
            ),
            (
                "hdmi-ossc",
                include_bytes!("../../../core/remote/src/main/assets/ir/hdmi/ossc-converter.ir"),
            ),
            (
                "camera-canon",
                include_bytes!(
                    "../../../core/remote/src/main/assets/ir/camera/canon-jjc-rm-e6a.ir"
                ),
            ),
            (
                "smartbox-bqeel",
                include_bytes!("../../../core/remote/src/main/assets/ir/smartbox/bqeel-r1-plus.ir"),
            ),
            (
                "lighting-adj",
                include_bytes!("../../../core/remote/src/main/assets/ir/lighting/adj-uc-ir.ir"),
            ),
            (
                "purifier-blueair",
                include_bytes!(
                    "../../../core/remote/src/main/assets/ir/purifier/blueair-t10i-t20i.ir"
                ),
            ),
            (
                "heater-blyss",
                include_bytes!("../../../core/remote/src/main/assets/ir/heater/blyss-ze-82.ir"),
            ),
        ];
        for (label, bytes) in assets {
            let parsed =
                parse_flipper_ir(bytes).unwrap_or_else(|err| panic!("{label} failed: {err:?}"));
            assert!(!parsed.is_empty(), "{label} must not be empty");
        }
    }
}
