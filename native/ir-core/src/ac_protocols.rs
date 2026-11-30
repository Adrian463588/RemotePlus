use crate::{NEC_CARRIER_HZ, ParseError};

pub const AC_FLAG_SWING_V: i32 = 1 << 0;
pub const AC_FLAG_SWING_H: i32 = 1 << 1;
pub const AC_FLAG_SLEEP: i32 = 1 << 2;
pub const AC_FLAG_TURBO: i32 = 1 << 3;
pub const AC_FLAG_ECO: i32 = 1 << 4;
pub const AC_FLAG_QUIET: i32 = 1 << 5;
pub const AC_FLAG_DISPLAY_LED: i32 = 1 << 6;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AcProtocol {
    Lg28,
    Coolix24,
    Gree64,
    DaikinArc,
    PanasonicAc,
    Mitsubishi144,
    SharpAc,
    SamsungAc,
    Tcl112,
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

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AcAirflow {
    Auto,
    High,
    Mid,
    Low,
    Fixed,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AcTrigger {
    FullState,
    PowerOn,
    PowerOff,
    SwingV,
    SwingH,
    AirflowDir,
    Timer,
    Sleep,
    Turbo,
    Eco,
    Quiet,
    DisplayLed,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct AcRequest {
    pub protocol: AcProtocol,
    pub power: bool,
    pub temp_c: u8,
    pub mode: AcMode,
    pub fan: AcFan,
    pub swing_v: bool,
    pub swing_h: bool,
    pub airflow: AcAirflow,
    pub timer_minutes: u16,
    pub sleep: bool,
    pub turbo: bool,
    pub eco: bool,
    pub quiet: bool,
    pub display_led: bool,
    pub trigger: AcTrigger,
}

impl AcProtocol {
    pub fn from_id(id: i32) -> Result<Self, ParseError> {
        match id {
            0 => Ok(Self::Lg28),
            1 => Ok(Self::Coolix24),
            2 => Ok(Self::Gree64),
            3 => Ok(Self::DaikinArc),
            4 => Ok(Self::PanasonicAc),
            5 => Ok(Self::Mitsubishi144),
            6 => Ok(Self::SharpAc),
            7 => Ok(Self::SamsungAc),
            8 => Ok(Self::Tcl112),
            _ => Err(ParseError::UnsupportedProtocol),
        }
    }
}

impl AcMode {
    pub fn from_id(id: i32) -> Result<Self, ParseError> {
        match id {
            0 => Ok(Self::Cool),
            1 => Ok(Self::Heat),
            2 => Ok(Self::Dry),
            3 => Ok(Self::Auto),
            4 => Ok(Self::Fan),
            _ => Err(ParseError::CommandOutOfRange),
        }
    }
}

impl AcFan {
    pub fn from_id(id: i32) -> Result<Self, ParseError> {
        match id {
            0 => Ok(Self::Auto),
            1 => Ok(Self::Low),
            2 => Ok(Self::Medium),
            3 => Ok(Self::High),
            _ => Err(ParseError::CommandOutOfRange),
        }
    }
}

impl AcAirflow {
    pub fn from_id(id: i32) -> Result<Self, ParseError> {
        match id {
            0 => Ok(Self::Auto),
            1 => Ok(Self::High),
            2 => Ok(Self::Mid),
            3 => Ok(Self::Low),
            4 => Ok(Self::Fixed),
            _ => Err(ParseError::CommandOutOfRange),
        }
    }
}

impl AcTrigger {
    pub fn from_id(id: i32) -> Result<Self, ParseError> {
        match id {
            0 => Ok(Self::FullState),
            1 => Ok(Self::PowerOn),
            2 => Ok(Self::PowerOff),
            3 => Ok(Self::SwingV),
            4 => Ok(Self::SwingH),
            5 => Ok(Self::AirflowDir),
            6 => Ok(Self::Timer),
            7 => Ok(Self::Sleep),
            8 => Ok(Self::Turbo),
            9 => Ok(Self::Eco),
            10 => Ok(Self::Quiet),
            11 => Ok(Self::DisplayLed),
            _ => Err(ParseError::CommandOutOfRange),
        }
    }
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
    Ok(finalize_lg_word(command16))
}

fn finalize_lg_word(command16: u32) -> u32 {
    let sum = ((command16 >> 12)
        + ((command16 >> 8) & 0xF)
        + ((command16 >> 4) & 0xF)
        + (command16 & 0xF))
        & 0xF;
    (0x88_u32 << 20) | (command16 << 4) | sum
}

fn encode_lg_request(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let word = match req.trigger {
        AcTrigger::SwingV => {
            if req.swing_v {
                0x881_3149
            } else {
                0x881_315A
            }
        }
        AcTrigger::SwingH => {
            if req.swing_h {
                0x881_316B
            } else {
                0x881_317C
            }
        }
        AcTrigger::AirflowDir => match req.airflow {
            AcAirflow::Auto => 0x881_3149,
            AcAirflow::High => 0x881_308C,
            AcAirflow::Mid => 0x881_306A,
            AcAirflow::Low => 0x881_3059,
            AcAirflow::Fixed => 0x881_3048,
        },
        AcTrigger::Turbo if req.power && req.turbo => 0x881_0089,
        AcTrigger::DisplayLed => 0x88C_00A6,
        AcTrigger::Sleep if req.power && req.sleep => 0x881_3E02,
        _ => encode_lg_ac_word(req.power, req.temp_c, req.mode, req.fan, req.swing_v)?,
    };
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
    Ok((word, timings))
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

fn encode_coolix_request(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(17..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let word = match req.trigger {
        AcTrigger::SwingV => 0xB2_6BE0,
        AcTrigger::SwingH => 0xB2_0FE0,
        AcTrigger::Sleep if req.power => 0xB2_E003,
        AcTrigger::Turbo if req.power => 0xB5_F5A2,
        AcTrigger::DisplayLed => 0xB5_F5A5,
        _ => encode_coolix_ac_word(req.power, req.temp_c, req.mode, req.fan, req.swing_v)?,
    };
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
    Ok((word, timings))
}

fn push_lsb_bytes(
    timings: &mut Vec<i32>,
    bytes: &[u8],
    bit_mark: i32,
    zero_space: i32,
    one_space: i32,
) {
    for &byte in bytes {
        for bit in 0..8 {
            timings.push(bit_mark);
            timings.push(if ((byte >> bit) & 1) == 1 {
                one_space
            } else {
                zero_space
            });
        }
    }
}

fn summary_word(bytes: &[u8], checksum_byte: u8) -> u32 {
    let prefix = if bytes.len() >= 3 {
        (u32::from(bytes[0]) << 16) | (u32::from(bytes[1]) << 8) | u32::from(bytes[2])
    } else {
        0
    };
    (prefix << 8) ^ (u32::from(checksum_byte) << 24) ^ u32::from(bytes.len() as u8)
}

fn encode_gree_64(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut state = [0x00_u8, 0x00, 0x20, 0x50, 0x00, 0x20, 0x00, 0x00];
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0,
        AcMode::Cool => 1,
        AcMode::Dry => 2,
        AcMode::Fan => 3,
        AcMode::Heat => 4,
    };
    let effective_temp = if req.mode == AcMode::Auto {
        25
    } else {
        req.temp_c
    };
    let fan_bits: u8 = if req.mode == AcMode::Dry {
        1
    } else {
        match req.fan {
            AcFan::Auto => 0,
            AcFan::Low => 1,
            AcFan::Medium => 2,
            AcFan::High => 3,
        }
    };
    state[0] = (mode_bits & 0x07)
        | if req.power { 1 << 3 } else { 0 }
        | ((fan_bits & 0x03) << 4)
        | if req.swing_v { 1 << 6 } else { 0 }
        | if req.sleep { 1 << 7 } else { 0 };

    let clamped_mins = req.timer_minutes.min(24 * 60);
    let timer_enabled = clamped_mins > 0;
    let hrs = clamped_mins / 60;
    let half_hr = if clamped_mins % 60 >= 30 { 1_u8 } else { 0 };
    let tens_hr = ((hrs / 10) as u8).min(2);
    let ones_hr = (hrs % 10) as u8;
    state[1] = ((effective_temp - 16) & 0x0F)
        | (half_hr << 4)
        | ((tens_hr & 0x03) << 5)
        | if timer_enabled { 1 << 7 } else { 0 };

    state[2] = (ones_hr & 0x0F)
        | if req.turbo { 1 << 4 } else { 0 }
        | if req.display_led { 1 << 5 } else { 0 }
        | if req.power { 1 << 6 } else { 0 };

    let swing_v_pos: u8 = if req.swing_v {
        1
    } else {
        match req.airflow {
            AcAirflow::Auto => 0,
            AcAirflow::High => 2,
            AcAirflow::Mid => 4,
            AcAirflow::Low => 6,
            AcAirflow::Fixed => 3,
        }
    };
    state[4] = (swing_v_pos & 0x0F) | if req.swing_h { 1 << 4 } else { 0 };
    let eco_bit = if req.eco { 1 << 2 } else { 0 };
    state[7] = eco_bit;

    let low_sum: u32 = state[0..4].iter().map(|&b| u32::from(b & 0x0F)).sum();
    let high_sum: u32 = state[4..7].iter().map(|&b| u32::from(b >> 4)).sum();
    let cs = ((low_sum + high_sum + 10) & 0x0F) as u8;
    state[7] |= cs << 4;

    let mut timings = Vec::with_capacity(139);
    timings.push(9_000);
    timings.push(4_500);
    push_lsb_bytes(&mut timings, &state[0..4], 620, 540, 1_600);
    // Gree YAW1F inter-block footer bits 0b010
    timings.extend_from_slice(&[620, 540, 620, 1_600, 620, 540, 620, 19_980]);
    push_lsb_bytes(&mut timings, &state[4..8], 620, 540, 1_600);
    timings.push(620);

    Ok((summary_word(&state, state[7]), timings))
}

fn encode_daikin_arc(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(18..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut state = [0_u8; 35];
    state[0] = 0x11;
    state[1] = 0xDA;
    state[2] = 0x27;
    state[4] = 0xC5;
    state[7] = state[0..7].iter().fold(0_u8, |acc, &b| acc.wrapping_add(b));

    state[8] = 0x11;
    state[9] = 0xDA;
    state[10] = 0x27;
    state[12] = 0x42;
    state[15] = state[8..15]
        .iter()
        .fold(0_u8, |acc, &b| acc.wrapping_add(b));

    state[16] = 0x11;
    state[17] = 0xDA;
    state[18] = 0x27;
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0b000,
        AcMode::Dry => 0b010,
        AcMode::Cool => 0b011,
        AcMode::Heat => 0b100,
        AcMode::Fan => 0b110,
    };
    let off_timer_bit = if req.timer_minutes > 0 { 1 << 2 } else { 0 };
    state[21] = if req.power { 1 } else { 0 } | off_timer_bit | (1 << 3) | (mode_bits << 4);
    state[22] = req.temp_c.saturating_mul(2);

    let fan_nibble: u8 = if req.quiet {
        0x0B
    } else {
        match req.fan {
            AcFan::Auto => 0x0A,
            AcFan::Low => 1,
            AcFan::Medium => 3,
            AcFan::High => 5,
        }
    };
    state[24] = (fan_nibble << 4) | if req.swing_v { 0x0F } else { 0x00 };
    state[25] = if req.swing_h { 0x0F } else { 0x00 };

    if req.timer_minutes > 0 {
        let mins = req.timer_minutes.min(23 * 60 + 59);
        state[27] = ((mins & 0x0F) as u8) << 4;
        state[28] = ((mins >> 4) & 0xFF) as u8;
    } else {
        state[27] = 0x06;
        state[28] = 0x60;
    }
    state[29] = if req.turbo { 1 } else { 0 } | if req.quiet { 1 << 5 } else { 0 };
    state[31] = 0xC0;
    state[32] = if req.eco { 1 << 2 } else { 0 };
    state[34] = state[16..34]
        .iter()
        .fold(0_u8, |acc, &b| acc.wrapping_add(b));

    let mut timings = Vec::with_capacity(571);
    for (idx, section) in [&state[0..8], &state[8..16], &state[16..35]]
        .iter()
        .enumerate()
    {
        timings.push(3_650);
        timings.push(1_623);
        push_lsb_bytes(&mut timings, section, 428, 428, 1_280);
        timings.push(428);
        if idx < 2 {
            timings.push(29_000);
        }
    }

    Ok((summary_word(&state[16..], state[34]), timings))
}

fn encode_panasonic_ac(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut state: [u8; 27] = [
        0x02, 0x20, 0xE0, 0x04, 0x00, 0x00, 0x00, 0x06, 0x02, 0x20, 0xE0, 0x04, 0x00, 0x00, 0x00,
        0x80, 0x00, 0x00, 0x00, 0x0E, 0xE0, 0x00, 0x00, 0x81, 0x00, 0x00, 0x00,
    ];
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0,
        AcMode::Dry => 2,
        AcMode::Cool => 3,
        AcMode::Heat => 4,
        AcMode::Fan => 6,
    };
    let effective_temp = if req.mode == AcMode::Fan {
        27
    } else {
        req.temp_c
    };
    let off_timer_bit = if req.timer_minutes > 0 { 1 << 2 } else { 0 };
    state[13] = if req.power { 1 } else { 0 } | off_timer_bit | (mode_bits << 4);
    state[14] = (effective_temp & 0x1F) << 1;

    let swing_v: u8 = if req.swing_v {
        0x0F
    } else {
        match req.airflow {
            AcAirflow::Auto => 0x0F,
            AcAirflow::High => 0x02,
            AcAirflow::Mid => 0x03,
            AcAirflow::Low => 0x04,
            AcAirflow::Fixed => 0x05,
        }
    };
    let fan_val: u8 = match req.fan {
        AcFan::Low => 1,
        AcFan::Medium => 2,
        AcFan::High => 3,
        AcFan::Auto => 7,
    };
    state[16] = (swing_v & 0x0F) | (((fan_val + 3) & 0x0F) << 4);
    state[17] = if req.swing_h { 0x0D } else { 0x06 };

    if req.timer_minutes > 0 {
        let mins = req.timer_minutes.min(23 * 60 + 59);
        state[19] = (state[19] & 0x0F) | (((mins & 0x0F) as u8) << 4);
        state[20] = ((mins >> 4) & 0x7F) as u8 | 0x80;
    }
    state[21] = if req.quiet {
        0x01
    } else if req.turbo {
        0x20
    } else {
        0x00
    };
    state[26] = state[0..26]
        .iter()
        .fold(0xF4_u8, |acc, &b| acc.wrapping_add(b));

    let mut timings = Vec::with_capacity(439);
    timings.push(3_456);
    timings.push(1_728);
    push_lsb_bytes(&mut timings, &state[0..8], 432, 432, 1_296);
    timings.push(432);
    timings.push(10_000);
    timings.push(3_456);
    timings.push(1_728);
    push_lsb_bytes(&mut timings, &state[8..27], 432, 432, 1_296);
    timings.push(432);

    Ok((summary_word(&state[13..], state[26]), timings))
}

fn encode_mitsubishi_144(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=31).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut state: [u8; 18] = [
        0x23, 0xCB, 0x26, 0x01, 0x00, 0x20, 0x08, 0x06, 0x30, 0x45, 0x67, 0x00, 0x00, 0x00, 0x00,
        0x00, 0x00, 0x00,
    ];
    state[5] = if req.power { 0x20 } else { 0x00 };
    let mode_bits: u8 = match req.mode {
        AcMode::Heat => 0b001,
        AcMode::Dry => 0b010,
        AcMode::Cool => 0b011,
        AcMode::Auto => 0b100,
        AcMode::Fan => 0b111,
    };
    state[6] = mode_bits << 3;
    state[7] = (req.temp_c - 16) & 0x0F;

    let mode_low: u8 = match req.mode {
        AcMode::Cool => 0x06,
        AcMode::Dry => 0x02,
        AcMode::Fan => 0x07,
        _ => 0x00,
    };
    let wide_vane: u8 = if req.swing_h { 0x80 } else { 0x30 };
    state[8] = wide_vane | mode_low;

    let (fan_bits, fan_auto): (u8, u8) = match req.fan {
        AcFan::Auto => (0, 0x80),
        AcFan::Low => (1, 0),
        AcFan::Medium => (2, 0),
        AcFan::High => (4, 0),
    };
    let vane_pos: u8 = if req.swing_v {
        0b111
    } else {
        match req.airflow {
            AcAirflow::Auto => 0b000,
            AcAirflow::High => 0b010,
            AcAirflow::Mid => 0b011,
            AcAirflow::Low => 0b100,
            AcAirflow::Fixed => 0b101,
        }
    };
    state[9] = fan_auto | 0x40 | ((vane_pos & 0x07) << 3) | (fan_bits & 0x07);

    if req.timer_minutes > 0 {
        let ticks = (req.timer_minutes / 10).min(144) as u8;
        state[10] = ticks;
        state[12] = 0x03;
    }
    state[14] = if req.eco { 0x20 } else { 0x00 };
    state[17] = state[0..17]
        .iter()
        .fold(0_u8, |acc, &b| acc.wrapping_add(b));

    let mut timings = Vec::with_capacity(583);
    for repeat_idx in 0..2 {
        timings.push(3_400);
        timings.push(1_750);
        push_lsb_bytes(&mut timings, &state, 450, 420, 1_300);
        timings.push(450);
        if repeat_idx == 0 {
            timings.push(17_100);
        }
    }

    Ok((summary_word(&state[5..], state[17]), timings))
}

fn encode_sharp_ac(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(15..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    if req.mode == AcMode::Fan {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut state: [u8; 13] = [
        0xAA, 0x5A, 0xCF, 0x10, 0x00, 0x01, 0x00, 0x00, 0x08, 0x80, 0x00, 0xE0, 0x01,
    ];
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0b00,
        AcMode::Heat => 0b01,
        AcMode::Cool => 0b10,
        AcMode::Dry => 0b11,
        AcMode::Fan => 0b00,
    };
    state[4] = if matches!(req.mode, AcMode::Auto | AcMode::Dry) {
        0x00
    } else {
        (req.temp_c - 15) & 0x0F
    };
    let power_special: u8 = if req.timer_minutes > 0 && req.trigger == AcTrigger::Timer {
        0x80
    } else if req.power {
        0x30
    } else {
        0x20
    };
    state[5] = power_special | 0x01;

    let fan_bits: u8 = match req.fan {
        AcFan::Auto => 2,
        AcFan::Low => 4,
        AcFan::Medium => 3,
        AcFan::High => 5,
    };
    state[6] = (mode_bits & 0x03) | ((fan_bits & 0x07) << 4);
    if req.timer_minutes > 0 {
        let hrs = ((req.timer_minutes / 60).clamp(1, 12)) as u8;
        state[7] = 0x80 | (hrs & 0x0F);
    }
    state[8] = if req.swing_v { 0b111 } else { 0b010 };
    state[10] = if req.turbo { 0x01 } else { 0x00 };

    let mut xorsum = state[0..12].iter().fold(0_u8, |acc, &b| acc ^ b);
    xorsum ^= state[12] & 0x0F;
    xorsum ^= xorsum >> 4;
    state[12] = (state[12] & 0x0F) | ((xorsum & 0x0F) << 4);

    let mut timings = Vec::with_capacity(211);
    timings.push(3_800);
    timings.push(1_900);
    push_lsb_bytes(&mut timings, &state, 470, 500, 1_400);
    timings.push(470);

    Ok((summary_word(&state[4..], state[12]), timings))
}

fn update_samsung_checksum(section: &mut [u8]) {
    let bits = section[0].count_ones()
        + (section[1] & 0x0F).count_ones()
        + (section[2] >> 4).count_ones()
        + section[3..7].iter().map(|&b| b.count_ones()).sum::<u32>();
    let cs = (bits as u8) ^ 0xFF;
    section[1] = (section[1] & 0x0F) | ((cs & 0x0F) << 4);
    section[2] = (section[2] & 0xF0) | ((cs >> 4) & 0x0F);
}

fn encode_samsung_ac(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut state: [u8; 14] = [
        0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, 0xF0, 0x01, 0x02, 0xAE, 0x71, 0x00, 0x15, 0xF0,
    ];
    state[5] = if req.sleep { 1 << 4 } else { 0 } | if req.quiet { 1 << 5 } else { 0 };
    state[6] = (state[6] & 0xCF) | if req.power { 0b11 << 4 } else { 0 };

    let swing_bits: u8 = match (req.swing_v, req.swing_h) {
        (true, true) => 0b100,
        (true, false) => 0b010,
        (false, true) => 0b011,
        (false, false) => 0b111,
    };
    state[9] = (state[9] & 0x0F) | ((swing_bits & 0x07) << 4);

    let special_bits: u8 = if req.turbo {
        0b011
    } else if req.eco {
        0b111
    } else {
        0b000
    };
    state[10] = (special_bits << 1) | if req.display_led { 1 << 4 } else { 0 };
    state[11] = ((req.temp_c - 16) & 0x0F) << 4;

    let fan_bits: u8 = if req.turbo {
        7
    } else if req.quiet || req.eco {
        0
    } else {
        match req.fan {
            AcFan::Auto => 0,
            AcFan::Low => 2,
            AcFan::Medium => 4,
            AcFan::High => 5,
        }
    };
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0,
        AcMode::Cool => 1,
        AcMode::Dry => 2,
        AcMode::Fan => 3,
        AcMode::Heat => 4,
    };
    state[12] = ((fan_bits & 0x07) << 1) | ((mode_bits & 0x07) << 4);
    state[13] = if req.power { 0b11 << 4 } else { 0 };

    update_samsung_checksum(&mut state[0..7]);
    update_samsung_checksum(&mut state[7..14]);

    let mut timings = Vec::with_capacity(231);
    for (idx, sec) in [&state[0..7], &state[7..14]].iter().enumerate() {
        timings.push(690);
        timings.push(17_844);
        push_lsb_bytes(&mut timings, sec, 586, 436, 1_432);
        timings.push(586);
        if idx == 0 {
            timings.push(2_886);
        }
    }

    Ok((summary_word(&state[7..], state[8]), timings))
}

fn encode_tcl_112(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=31).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut state: [u8; 14] = [
        0x23, 0xCB, 0x26, 0x01, 0x00, 0x24, 0x03, 0x07, 0x40, 0x00, 0x00, 0x00, 0x00, 0x03,
    ];
    let has_timer = req.timer_minutes > 0;
    state[5] = if req.power { 1 << 2 } else { 0 }
        | if has_timer { 1 << 3 } else { 0 }
        | if req.quiet { 1 << 5 } else { 0 }
        | if !req.display_led { 1 << 6 } else { 0 }
        | if req.eco { 1 << 7 } else { 0 };

    let mode_bits: u8 = match req.mode {
        AcMode::Heat => 1,
        AcMode::Dry => 2,
        AcMode::Cool => 3,
        AcMode::Fan => 7,
        AcMode::Auto => 8,
    };
    state[6] = (mode_bits & 0x0F) | if req.turbo { 1 << 6 } else { 0 };
    state[7] = (31 - req.temp_c) & 0x0F;

    let fan_bits: u8 = if req.turbo {
        5
    } else if req.quiet {
        1
    } else {
        match req.fan {
            AcFan::Auto => 0,
            AcFan::Low => 2,
            AcFan::Medium => 3,
            AcFan::High => 5,
        }
    };
    let swing_v: u8 = if req.swing_v || req.turbo {
        0b111
    } else {
        match req.airflow {
            AcAirflow::Auto => 0b000,
            AcAirflow::High => 0b010,
            AcAirflow::Mid => 0b011,
            AcAirflow::Low => 0b100,
            AcAirflow::Fixed => 0b101,
        }
    };
    state[8] = (fan_bits & 0x07) | ((swing_v & 0x07) << 3) | if has_timer { 1 << 6 } else { 0 };
    if has_timer {
        let units = (req.timer_minutes / 30).clamp(1, 48) as u8;
        state[9] = (units & 0x3F) << 1;
    }
    state[12] = if req.swing_h { 1 << 3 } else { 0 } | (1 << 7);
    state[13] = state[0..13]
        .iter()
        .fold(0x0F_u8, |acc, &b| acc.wrapping_add(b));

    let mut timings = Vec::with_capacity(227);
    timings.push(3_000);
    timings.push(1_650);
    push_lsb_bytes(&mut timings, &state, 500, 325, 1_050);
    timings.push(500);

    Ok((summary_word(&state[5..], state[13]), timings))
}

/// Packs extended AC full-state frame `[carrier_hz, summary_word, timings_len, ...timings_us]`.
pub fn encode_ac_request_packed(req: &AcRequest) -> Result<Vec<i32>, ParseError> {
    let (word, timings) = match req.protocol {
        AcProtocol::Lg28 => encode_lg_request(req)?,
        AcProtocol::Coolix24 => encode_coolix_request(req)?,
        AcProtocol::Gree64 => encode_gree_64(req)?,
        AcProtocol::DaikinArc => encode_daikin_arc(req)?,
        AcProtocol::PanasonicAc => encode_panasonic_ac(req)?,
        AcProtocol::Mitsubishi144 => encode_mitsubishi_144(req)?,
        AcProtocol::SharpAc => encode_sharp_ac(req)?,
        AcProtocol::SamsungAc => encode_samsung_ac(req)?,
        AcProtocol::Tcl112 => encode_tcl_112(req)?,
    };
    crate::validate_frame(NEC_CARRIER_HZ, &timings)?;
    let mut packed = Vec::with_capacity(3 + timings.len());
    packed.push(NEC_CARRIER_HZ);
    packed.push(word as i32);
    packed.push(timings.len() as i32);
    packed.extend_from_slice(&timings);
    Ok(packed)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn base_req(protocol: AcProtocol) -> AcRequest {
        AcRequest {
            protocol,
            power: true,
            temp_c: 24,
            mode: AcMode::Cool,
            fan: AcFan::Auto,
            swing_v: false,
            swing_h: false,
            airflow: AcAirflow::Auto,
            timer_minutes: 0,
            sleep: false,
            turbo: false,
            eco: false,
            quiet: false,
            display_led: true,
            trigger: AcTrigger::FullState,
        }
    }

    #[test]
    fn lg_and_coolix_discrete_triggers_fix_ignored_swing_and_extras() {
        let mut lg = base_req(AcProtocol::Lg28);
        lg.swing_v = true;
        lg.trigger = AcTrigger::SwingV;
        let swing_on = encode_ac_request_packed(&lg).expect("LG SwingV ON");
        lg.swing_v = false;
        let swing_off = encode_ac_request_packed(&lg).expect("LG SwingV OFF");
        assert_eq!(swing_on[1], 0x881_3149_u32 as i32);
        assert_eq!(swing_off[1], 0x881_315A_u32 as i32);

        lg.trigger = AcTrigger::DisplayLed;
        assert_eq!(
            encode_ac_request_packed(&lg).unwrap()[1],
            0x88C_00A6_u32 as i32
        );

        let mut coolix = base_req(AcProtocol::Coolix24);
        coolix.trigger = AcTrigger::SwingV;
        assert_eq!(
            encode_ac_request_packed(&coolix).unwrap()[1],
            0xB2_6BE0_u32 as i32
        );
        coolix.trigger = AcTrigger::Turbo;
        assert_eq!(
            encode_ac_request_packed(&coolix).unwrap()[1],
            0xB5_F5A2_u32 as i32
        );
    }

    #[test]
    fn all_nine_ac_protocols_stay_within_android_limits_and_react_to_state_changes() {
        for proto in [
            AcProtocol::Lg28,
            AcProtocol::Coolix24,
            AcProtocol::Gree64,
            AcProtocol::DaikinArc,
            AcProtocol::PanasonicAc,
            AcProtocol::Mitsubishi144,
            AcProtocol::SharpAc,
            AcProtocol::SamsungAc,
            AcProtocol::Tcl112,
        ] {
            let r1 = base_req(proto);
            let p1 = encode_ac_request_packed(&r1).expect("base encode");
            assert_eq!(p1[0], 38_000);
            assert!(p1[2] > 20 && p1[2] <= crate::MAX_TIMINGS as i32);

            let mut r2 = r1;
            r2.temp_c = 21;
            let p2 = encode_ac_request_packed(&r2).expect("temp change");
            assert_ne!(p1, p2, "Temp change must alter frame for {proto:?}");

            let mut r_off = r1;
            r_off.power = false;
            let p_off = encode_ac_request_packed(&r_off).expect("power off");
            assert_ne!(p1, p_off, "Power OFF must alter frame for {proto:?}");
        }
    }

    #[test]
    fn sharp_rejects_fan_mode_and_daikin_rejects_17c() {
        let mut sharp = base_req(AcProtocol::SharpAc);
        sharp.mode = AcMode::Fan;
        assert_eq!(
            encode_ac_request_packed(&sharp),
            Err(ParseError::CommandOutOfRange)
        );

        let mut daikin = base_req(AcProtocol::DaikinArc);
        daikin.temp_c = 17;
        assert_eq!(
            encode_ac_request_packed(&daikin),
            Err(ParseError::CommandOutOfRange)
        );
    }

    #[test]
    fn samsung_section_checksum_matches_irremote_esp8266_vector() {
        let mut sec = [0x02, 0x02, 0x00, 0x00, 0x00, 0x00, 0xF0];
        update_samsung_checksum(&mut sec);
        assert_eq!(sec[1], 0x92);
        assert_eq!(sec[2], 0x0F);
    }
}
