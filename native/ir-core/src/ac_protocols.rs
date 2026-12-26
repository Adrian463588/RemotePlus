use crate::{NEC_CARRIER_HZ, ParseError};

pub const AC_FLAG_SWING_V: i32 = 1 << 0;
pub const AC_FLAG_SWING_H: i32 = 1 << 1;
pub const AC_FLAG_SLEEP: i32 = 1 << 2;
pub const AC_FLAG_TURBO: i32 = 1 << 3;
pub const AC_FLAG_ECO: i32 = 1 << 4;
pub const AC_FLAG_QUIET: i32 = 1 << 5;
pub const AC_FLAG_DISPLAY_LED: i32 = 1 << 6;
pub const AC_FLAG_ECO_LEVEL_SHIFT: i32 = 8;
pub const AC_FLAG_ECO_LEVEL_MASK: i32 = 0x3;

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
    Lg2Dual28,
    Midea48,
    HaierAc,
    ToshibaAc,
    FujitsuAc,
    Kelvinator64,
    LgEsaver28,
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
    pub eco_level: u8,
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
            9 => Ok(Self::Lg2Dual28),
            10 => Ok(Self::Midea48),
            11 => Ok(Self::HaierAc),
            12 => Ok(Self::ToshibaAc),
            13 => Ok(Self::FujitsuAc),
            14 => Ok(Self::Kelvinator64),
            15 => Ok(Self::LgEsaver28),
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

fn encode_lg_request(
    req: &AcRequest,
    is_dual_inverter: bool,
    is_esaver: bool,
) -> Result<(u32, Vec<i32>), ParseError> {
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
        AcTrigger::Eco => {
            if !req.power {
                return Err(ParseError::CommandOutOfRange);
            }
            if is_esaver {
                if req.eco {
                    0x881_0045
                } else {
                    encode_lg_ac_word(true, req.temp_c, req.mode, req.fan, req.swing_v)?
                }
            } else if !req.eco {
                // ESPHome climate_ir_lg COOL_ENERG_CTRL_OFF (0x88C0000 | 0x7F0 | checksum 0x2)
                0x88C_7F02
            } else {
                // ESPHome climate_ir_lg COOL_ENERG_CTRL_80/60/40
                match req.eco_level {
                    2 => 0x88C_7E01,
                    3 => 0x88C_8004,
                    _ => 0x88C_7D00,
                }
            }
        }
        AcTrigger::Quiet => {
            if !req.power {
                return Err(ParseError::CommandOutOfRange);
            }
            // ESPHome climate_ir_lg QUIET_OUTDOOR_ON/OFF
            if req.quiet { 0x88C_A60C } else { 0x88C_A70D }
        }
        _ => encode_lg_ac_word(req.power, req.temp_c, req.mode, req.fan, req.swing_v)?,
    };
    let (hdr_mark, hdr_space, bit_mark) = if is_dual_inverter {
        (3_200, 9_900, 480)
    } else {
        (8_500, 4_250, 550)
    };
    let mut timings = Vec::with_capacity(59);
    timings.push(hdr_mark);
    timings.push(hdr_space);
    for shift in (0..28).rev() {
        timings.push(bit_mark);
        timings.push(if ((word >> shift) & 1) == 1 {
            1_600
        } else {
            550
        });
    }
    timings.push(bit_mark);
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
    // IRremoteESP8266 kCoolixDefaultRepeat = 1, kCoolixMinGap = 5244 us (199 pulses total).
    const COOLIX_REPEAT_COUNT: usize = 2;
    const COOLIX_MIN_GAP_US: i32 = 5_244;
    let mut timings = Vec::with_capacity(COOLIX_REPEAT_COUNT * 99 + (COOLIX_REPEAT_COUNT - 1));
    for repeat_idx in 0..COOLIX_REPEAT_COUNT {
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
        if repeat_idx + 1 < COOLIX_REPEAT_COUNT {
            timings.push(COOLIX_MIN_GAP_US);
        }
    }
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

fn push_msb_bytes(
    timings: &mut Vec<i32>,
    bytes: &[u8],
    bit_mark: i32,
    zero_space: i32,
    one_space: i32,
) {
    for &byte in bytes {
        for bit in (0..8).rev() {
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

const SAMSUNG_AC_HDR_MARK: i32 = 690;
const SAMSUNG_AC_HDR_SPACE: i32 = 17_844;
const SAMSUNG_AC_SECTION_MARK: i32 = 3_086;
const SAMSUNG_AC_SECTION_SPACE: i32 = 8_864;
const SAMSUNG_AC_SECTION_GAP: i32 = 2_886;
const SAMSUNG_AC_BIT_MARK: i32 = 586;
const SAMSUNG_AC_ONE_SPACE: i32 = 1_432;
const SAMSUNG_AC_ZERO_SPACE: i32 = 436;

fn update_samsung_checksum(section: &mut [u8]) {
    let bits = section[0].count_ones()
        + (section[1] & 0x0F).count_ones()
        + (section[2] >> 4).count_ones()
        + section[3..7].iter().map(|&b| b.count_ones()).sum::<u32>();
    let cs = (bits as u8) ^ 0xFF;
    section[1] = (section[1] & 0x0F) | ((cs & 0x0F) << 4);
    section[2] = (section[2] & 0xF0) | ((cs >> 4) & 0x0F);
}

fn build_samsung_section0(power: bool, sleep: bool, quiet: bool) -> [u8; 7] {
    let mut sec = [0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, 0xC0];
    sec[5] = if sleep { 1 << 4 } else { 0 } | if quiet { 1 << 5 } else { 0 };
    if power {
        sec[6] |= 0b11 << 4;
    }
    update_samsung_checksum(&mut sec);
    sec
}

fn build_samsung_extended_middle(sleep: bool) -> [u8; 7] {
    let mut sec = [0x01, 0xD2, 0x0F, 0x00, 0x00, 0x00, 0x00];
    if sleep {
        sec[5] |= 1 << 3;
    }
    update_samsung_checksum(&mut sec);
    sec
}

fn build_samsung_state_section(
    req: &AcRequest,
    swing_bits: u8,
    special_bits: u8,
    fan_bits: u8,
    mode_bits: u8,
) -> [u8; 7] {
    let mut sec = [0x01, 0x02, 0x80, 0x61, 0x00, 0x01, 0xC0];
    sec[2] |= (swing_bits & 0x07) << 4;
    sec[3] |= ((special_bits & 0x07) << 1) | if req.display_led { 1 << 4 } else { 0 };
    sec[4] = ((req.temp_c - 16) & 0x0F) << 4;
    sec[5] |= ((fan_bits & 0x07) << 1) | ((mode_bits & 0x07) << 4);
    if req.power {
        sec[6] |= 0b11 << 4;
    }
    update_samsung_checksum(&mut sec);
    sec
}

fn encode_samsung_sections(sections: &[&[u8; 7]]) -> Vec<i32> {
    let capacity = 2 + sections.len() * 115 + sections.len().saturating_sub(1);
    let mut timings = Vec::with_capacity(capacity);
    timings.push(SAMSUNG_AC_HDR_MARK);
    timings.push(SAMSUNG_AC_HDR_SPACE);
    for (idx, sec) in sections.iter().enumerate() {
        timings.push(SAMSUNG_AC_SECTION_MARK);
        timings.push(SAMSUNG_AC_SECTION_SPACE);
        push_lsb_bytes(
            &mut timings,
            *sec,
            SAMSUNG_AC_BIT_MARK,
            SAMSUNG_AC_ZERO_SPACE,
            SAMSUNG_AC_ONE_SPACE,
        );
        timings.push(SAMSUNG_AC_BIT_MARK);
        if idx + 1 < sections.len() {
            timings.push(SAMSUNG_AC_SECTION_GAP);
        }
    }
    timings
}

fn encode_samsung_ac(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }

    // Matches IRremoteESP8266 IRSamsungAc mutual-exclusion and Auto2 rules.
    let quiet = req.quiet && !req.turbo;
    let swing_v = req.swing_v || req.eco;
    let swing_bits: u8 = match (swing_v, req.swing_h) {
        (true, true) => 0b100,
        (true, false) => 0b010,
        (false, true) => 0b011,
        (false, false) => 0b111,
    };
    let special_bits: u8 = if req.turbo {
        0b011
    } else if req.eco {
        0b111
    } else {
        0b000
    };
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0,
        AcMode::Cool => 1,
        AcMode::Dry => 2,
        AcMode::Fan => 3,
        AcMode::Heat => 4,
    };
    let fan_bits: u8 = if req.mode == AcMode::Auto {
        6
    } else if req.turbo {
        7
    } else if quiet || req.eco {
        0
    } else {
        match req.fan {
            AcFan::Auto => 0,
            AcFan::Low => 2,
            AcFan::Medium => 4,
            AcFan::High => 5,
        }
    };

    let sec0 = build_samsung_section0(req.power, req.sleep, quiet);
    let sec_state = build_samsung_state_section(req, swing_bits, special_bits, fan_bits, mode_bits);
    let send_extended = matches!(
        req.trigger,
        AcTrigger::PowerOn | AcTrigger::PowerOff | AcTrigger::Sleep
    );
    let timings = if send_extended {
        let sec_mid = build_samsung_extended_middle(req.sleep);
        encode_samsung_sections(&[&sec0, &sec_mid, &sec_state])
    } else {
        encode_samsung_sections(&[&sec0, &sec_state])
    };
    let packet_word = u32::from_be_bytes([sec0[1], sec_state[2], sec_state[4], sec_state[5]]);
    Ok((packet_word, timings))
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

pub fn midea_checksum(bytes_1_to_5: [u8; 5]) -> u8 {
    let sum = bytes_1_to_5
        .iter()
        .fold(0_u8, |acc, &b| acc.wrapping_add(b.reverse_bits()));
    0_u8.wrapping_sub(sum).reverse_bits()
}

fn encode_midea_48(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(17..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let state48: u64 = match req.trigger {
        AcTrigger::SwingV => 0xA201_FFFF_FF7C,
        AcTrigger::Eco => 0xA202_FFFF_FF7E,
        AcTrigger::DisplayLed => 0xA208_FFFF_FF75,
        AcTrigger::Turbo => 0xA209_FFFF_FF74,
        AcTrigger::Quiet => {
            if req.quiet {
                0xA212_FFFF_FF6E
            } else {
                0xA213_FFFF_FF6F
            }
        }
        _ => {
            let mode_bits: u8 = match req.mode {
                AcMode::Cool => 0,
                AcMode::Dry => 1,
                AcMode::Auto => 2,
                AcMode::Heat => 3,
                AcMode::Fan => 4,
            };
            let fan_bits: u8 = match req.fan {
                AcFan::Auto => 0,
                AcFan::Low => 1,
                AcFan::Medium => 2,
                AcFan::High => 3,
            };
            let b5 = 0xA1_u8;
            let b4 = if req.power && req.trigger != AcTrigger::PowerOff {
                1 << 7
            } else {
                0
            } | if req.sleep { 1 << 6 } else { 0 }
                | ((fan_bits & 0x03) << 3)
                | (mode_bits & 0x07);
            let b3 = 0x40_u8 | ((req.temp_c - 17) & 0x1F);
            let b2 = if req.timer_minutes > 0 {
                let half_hours = ((req.timer_minutes / 30).clamp(1, 48) as u8) & 0x3F;
                0x80 | (half_hours << 1) | 0x01
            } else {
                0xFF
            };
            let b1 = 0xFF_u8;
            let b0 = midea_checksum([b1, b2, b3, b4, b5]);
            (u64::from(b5) << 40)
                | (u64::from(b4) << 32)
                | (u64::from(b3) << 24)
                | (u64::from(b2) << 16)
                | (u64::from(b1) << 8)
                | u64::from(b0)
        }
    };
    let bytes = [
        ((state48 >> 40) & 0xFF) as u8,
        ((state48 >> 32) & 0xFF) as u8,
        ((state48 >> 24) & 0xFF) as u8,
        ((state48 >> 16) & 0xFF) as u8,
        ((state48 >> 8) & 0xFF) as u8,
        (state48 & 0xFF) as u8,
    ];
    let inv_bytes = bytes.map(|b| !b);
    let mut timings = Vec::with_capacity(199);
    timings.push(4_480);
    timings.push(4_480);
    push_msb_bytes(&mut timings, &bytes, 560, 560, 1_680);
    timings.push(560);
    timings.push(5_600);
    timings.push(4_480);
    timings.push(4_480);
    push_msb_bytes(&mut timings, &inv_bytes, 560, 560, 1_680);
    timings.push(560);
    Ok(((state48 & 0xFFFF_FFFF) as u32, timings))
}

fn encode_haier_ac(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let cmd: u8 = if !req.power || req.trigger == AcTrigger::PowerOff {
        0
    } else {
        match req.trigger {
            AcTrigger::PowerOn => 1,
            AcTrigger::FullState => 2,
            AcTrigger::Sleep => 8,
            AcTrigger::Timer => 9,
            AcTrigger::SwingV | AcTrigger::SwingH | AcTrigger::AirflowDir => 13,
            _ => 1,
        }
    };
    let fan_bits: u8 = match req.fan {
        AcFan::Auto => 0,
        AcFan::High => 1,
        AcFan::Medium => 2,
        AcFan::Low => 3,
    };
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0,
        AcMode::Cool => 1,
        AcMode::Dry => 2,
        AcMode::Heat => 3,
        AcMode::Fan => 4,
    };
    let mut state = [0_u8; 9];
    state[0] = 0xA5;
    state[1] = (((req.temp_c - 16) & 0x0F) << 4) | (cmd & 0x0F);
    state[2] = (if req.swing_v { 0b11 << 6 } else { 0 }) | 0x20;
    state[3] = if req.timer_minutes > 0 { 0x40 } else { 0x00 };
    state[4] = if req.timer_minutes > 0 {
        ((req.timer_minutes / 60).clamp(1, 23) as u8) & 0x1F
    } else {
        12
    };
    state[5] = (fan_bits & 0x03) << 6;
    state[6] = (mode_bits & 0x07) << 5;
    state[7] = if req.sleep { 0x40 } else { 0x00 };
    state[8] = state[0..8].iter().fold(0_u8, |acc, &b| acc.wrapping_add(b));

    let mut timings = Vec::with_capacity(149);
    timings.extend_from_slice(&[3_000, 3_000, 3_000, 4_300]);
    push_msb_bytes(&mut timings, &state, 520, 650, 1_650);
    timings.push(520);
    Ok((summary_word(&state[1..], state[8]), timings))
}

fn encode_toshiba_ac(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(17..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let is_on = req.power && req.trigger != AcTrigger::PowerOff;
    let use_long = is_on && (req.turbo || req.eco);
    let len = if use_long { 10 } else { 9 };
    let mode_bits: u8 = if !is_on {
        7
    } else {
        match req.mode {
            AcMode::Auto => 0,
            AcMode::Cool => 1,
            AcMode::Dry => 2,
            AcMode::Heat => 3,
            AcMode::Fan => 4,
        }
    };
    let fan_bits: u8 = if req.quiet {
        2
    } else {
        match req.fan {
            AcFan::Auto => 0,
            AcFan::Low => 2,
            AcFan::Medium => 4,
            AcFan::High => 6,
        }
    };
    let swing_bits: u8 = if req.swing_v { 1 } else { 2 };
    let mut state = [0_u8; 10];
    state[0] = 0xF2;
    state[1] = 0x0D;
    state[2] = (len as u8 - 6) & 0x0F;
    state[3] = !state[2];
    state[4] = 0x01 | if use_long { 1 << 3 } else { 0 };
    state[5] = (swing_bits & 0x07) | (((req.temp_c - 17) & 0x0F) << 4);
    state[6] = (mode_bits & 0x07) | ((fan_bits & 0x07) << 5);
    state[7] = 0x00;
    if use_long {
        state[8] = if req.turbo { 1 } else { 3 };
        state[9] = state[0..9].iter().fold(0_u8, |acc, &b| acc ^ b);
    } else {
        state[8] = state[0..8].iter().fold(0_u8, |acc, &b| acc ^ b);
    }
    let payload = &state[..len];
    let mut timings = Vec::with_capacity(2 + len * 16 + 1);
    timings.push(4_400);
    timings.push(4_300);
    push_msb_bytes(&mut timings, payload, 580, 490, 1_600);
    timings.push(580);
    Ok((summary_word(&state[4..], payload[len - 1]), timings))
}

fn encode_fujitsu_ac(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mut timings = Vec::with_capacity(259);
    timings.push(3_324);
    timings.push(1_574);
    if !req.power || req.trigger == AcTrigger::PowerOff {
        let short = [0x14_u8, 0x63, 0x00, 0x10, 0x10, 0x02, 0xFD];
        push_lsb_bytes(&mut timings, &short, 448, 390, 1_182);
        timings.push(448);
        return Ok((summary_word(&short[3..], short[6]), timings));
    }
    if req.trigger == AcTrigger::Eco || req.trigger == AcTrigger::Turbo {
        let cmd = if req.trigger == AcTrigger::Turbo {
            0x39_u8
        } else {
            0x09_u8
        };
        let short = [0x14_u8, 0x63, 0x00, 0x10, 0x10, cmd, !cmd];
        push_lsb_bytes(&mut timings, &short, 448, 390, 1_182);
        timings.push(448);
        return Ok((summary_word(&short[3..], short[6]), timings));
    }
    let mut state = [0_u8; 16];
    state[0] = 0x14;
    state[1] = 0x63;
    state[2] = 0x00;
    state[3] = 0x10;
    state[4] = 0x10;
    state[5] = 0xFE;
    state[6] = 0x09;
    state[7] = 0x30;
    let power_on_bit = if matches!(req.trigger, AcTrigger::PowerOn | AcTrigger::FullState) {
        1_u8
    } else {
        0_u8
    };
    state[8] = (((req.temp_c - 16) & 0x3F) << 2) | power_on_bit;
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0,
        AcMode::Cool => 1,
        AcMode::Dry => 2,
        AcMode::Fan => 3,
        AcMode::Heat => 4,
    };
    let timer_type: u8 = if req.timer_minutes > 0 { 1 } else { 0 };
    state[9] = (mode_bits & 0x07) | ((timer_type & 0x03) << 4);
    let fan_bits: u8 = if req.quiet {
        4
    } else {
        match req.fan {
            AcFan::Auto => 0,
            AcFan::High => 1,
            AcFan::Medium => 2,
            AcFan::Low => 3,
        }
    };
    let swing_bits: u8 = match (req.swing_v, req.swing_h) {
        (false, false) => 0,
        (true, false) => 1,
        (false, true) => 2,
        (true, true) => 3,
    };
    state[10] = (fan_bits & 0x07) | ((swing_bits & 0x03) << 4);
    if req.timer_minutes > 0 {
        let mins = req.timer_minutes.clamp(1, 720);
        state[11] = (mins & 0xFF) as u8;
        state[12] = (((mins >> 8) & 0x07) as u8) | 0x08;
    }
    state[14] = 0x20;
    let sum = state[7..15]
        .iter()
        .fold(0_u8, |acc, &b| acc.wrapping_add(b));
    state[15] = 0_u8.wrapping_sub(sum);
    push_lsb_bytes(&mut timings, &state, 448, 390, 1_182);
    timings.push(448);
    Ok((summary_word(&state[7..], state[15]), timings))
}

pub fn kelvinator_block_checksum(block: &[u8]) -> u8 {
    let mut sum = 10_u8;
    for &b in block.iter().take(4) {
        sum = sum.wrapping_add(b & 0x0F);
    }
    for &b in block.iter().skip(4).take(3) {
        sum = sum.wrapping_add(b >> 4);
    }
    sum & 0x0F
}

fn encode_kelvinator_64(req: &AcRequest) -> Result<(u32, Vec<i32>), ParseError> {
    if !(16..=30).contains(&req.temp_c) {
        return Err(ParseError::CommandOutOfRange);
    }
    let mode_bits: u8 = match req.mode {
        AcMode::Auto => 0,
        AcMode::Cool => 1,
        AcMode::Dry => 2,
        AcMode::Fan => 3,
        AcMode::Heat => 4,
    };
    let eff_temp = if matches!(req.mode, AcMode::Auto | AcMode::Dry) {
        25
    } else {
        req.temp_c
    };
    let fan_idx: u8 = if req.turbo {
        5
    } else {
        match req.fan {
            AcFan::Auto => 0,
            AcFan::Low => 1,
            AcFan::Medium => 3,
            AcFan::High => 5,
        }
    };
    let basic_fan = fan_idx.min(3);
    let mut state = [0_u8; 16];
    state[0] = (mode_bits & 0x07)
        | if req.power && req.trigger != AcTrigger::PowerOff {
            1 << 3
        } else {
            0
        }
        | ((basic_fan & 0x03) << 4)
        | if req.swing_v || req.swing_h {
            1 << 6
        } else {
            0
        }
        | if req.sleep { 1 << 7 } else { 0 };
    state[1] = (eff_temp - 16) & 0x0F;
    state[2] = if req.turbo { 1 << 4 } else { 0 }
        | if req.display_led { 1 << 5 } else { 0 }
        | if req.eco { 1 << 6 } else { 0 };
    state[3] = 0x50;
    state[4] = (if req.swing_v { 1 } else { 0 }) | if req.swing_h { 1 << 4 } else { 0 };
    state[7] = kelvinator_block_checksum(&state[0..8]) << 4;

    state[8] = state[0];
    state[9] = state[1];
    state[10] = state[2];
    state[11] = 0x70;
    state[12] = if req.quiet { 1 << 7 } else { 0 };
    state[14] = (fan_idx & 0x07) << 4;
    state[15] = kelvinator_block_checksum(&state[8..16]) << 4;

    let mut timings = Vec::with_capacity(279);
    for (block_idx, block_start) in [0_usize, 8_usize].iter().enumerate() {
        timings.push(9_010);
        timings.push(4_505);
        push_lsb_bytes(
            &mut timings,
            &state[*block_start..*block_start + 4],
            680,
            510,
            1_530,
        );
        // 3-bit command footer 0b010 LSB-first
        for bit in 0..3 {
            timings.push(680);
            timings.push(if ((0b010_u8 >> bit) & 1) == 1 {
                1_530
            } else {
                510
            });
        }
        timings.push(680);
        timings.push(19_975);
        push_lsb_bytes(
            &mut timings,
            &state[*block_start + 4..*block_start + 8],
            680,
            510,
            1_530,
        );
        timings.push(680);
        if block_idx == 0 {
            timings.push(39_950);
        }
    }
    Ok((summary_word(&state[0..], state[7]), timings))
}

/// Packs extended AC full-state frame `[carrier_hz, summary_word, timings_len, ...timings_us]`.
pub fn encode_ac_request_packed(req: &AcRequest) -> Result<Vec<i32>, ParseError> {
    let (word, timings) = match req.protocol {
        AcProtocol::Lg28 => encode_lg_request(req, false, false)?,
        AcProtocol::Coolix24 => encode_coolix_request(req)?,
        AcProtocol::Gree64 => encode_gree_64(req)?,
        AcProtocol::DaikinArc => encode_daikin_arc(req)?,
        AcProtocol::PanasonicAc => encode_panasonic_ac(req)?,
        AcProtocol::Mitsubishi144 => encode_mitsubishi_144(req)?,
        AcProtocol::SharpAc => encode_sharp_ac(req)?,
        AcProtocol::SamsungAc => encode_samsung_ac(req)?,
        AcProtocol::Tcl112 => encode_tcl_112(req)?,
        AcProtocol::Lg2Dual28 => encode_lg_request(req, true, false)?,
        AcProtocol::Midea48 => encode_midea_48(req)?,
        AcProtocol::HaierAc => encode_haier_ac(req)?,
        AcProtocol::ToshibaAc => encode_toshiba_ac(req)?,
        AcProtocol::FujitsuAc => encode_fujitsu_ac(req)?,
        AcProtocol::Kelvinator64 => encode_kelvinator_64(req)?,
        AcProtocol::LgEsaver28 => encode_lg_request(req, false, true)?,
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
            eco_level: 0,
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

    #[test]
    fn lg2_dual_inverter_uses_distinct_3200_9900_preamble_and_480_bit_mark() {
        let lg1 = encode_ac_request_packed(&base_req(AcProtocol::Lg28)).expect("LG1 valid");
        let lg2 =
            encode_ac_request_packed(&base_req(AcProtocol::Lg2Dual28)).expect("LG2 Dual valid");
        assert_eq!(lg1[0], 38_000);
        assert_eq!(lg2[0], 38_000);
        // Same 28-bit LG command word, distinct Dual Inverter timing header & bit mark
        assert_eq!(lg1[1], lg2[1]);
        assert_eq!(lg1[3..6], [8_500, 4_250, 550]);
        assert_eq!(lg2[3..6], [3_200, 9_900, 480]);
        assert_eq!(*lg2.last().unwrap(), 480);
    }

    #[test]
    fn all_ac_protocols_stay_within_android_limits_and_react_to_state_changes() {
        for id in 0..=15 {
            let proto = AcProtocol::from_id(id).expect("valid AC protocol id");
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

            let mut too_cold = r1;
            too_cold.temp_c = 10;
            assert_eq!(
                encode_ac_request_packed(&too_cold),
                Err(ParseError::CommandOutOfRange),
                "Temp below min must fail for {proto:?}"
            );
        }
    }

    #[test]
    fn midea_haier_toshiba_fujitsu_kelvinator_checksums_and_vectors_match_reference() {
        // Midea 48-bit golden checksum vector: 0xA1826FFFFF62 (Auto 25C) & 17C Cool Low 0xA18840FFFF56
        assert_eq!(midea_checksum([0xFF, 0xFF, 0x6F, 0x82, 0xA1]), 0x62);
        assert_eq!(midea_checksum([0xFF, 0xFF, 0x40, 0x88, 0xA1]), 0x56);
        assert_eq!(midea_checksum([0xFF, 0xFF, 0x4D, 0x88, 0xA1]), 0x5D);
        let midea = encode_ac_request_packed(&base_req(AcProtocol::Midea48)).expect("Midea48");
        // Header 4480/4480 + 48 normal bits + footer/gap (560, 5600) + 48 inverted bits + 560 = 199 timings
        assert_eq!(midea[2], 199);
        assert_eq!(&midea[3..5], &[4_480, 4_480]);

        // Haier AC prefix 0xA5 + 3000/3000 + 3000/4300 header + 9 MSB bytes
        let haier = encode_ac_request_packed(&base_req(AcProtocol::HaierAc)).expect("HaierAc");
        assert_eq!(&haier[3..7], &[3_000, 3_000, 3_000, 4_300]);
        assert_eq!(haier[2], 149);

        // Toshiba XOR checksum & Turbo 10-byte extension
        let mut tosh_req = base_req(AcProtocol::ToshibaAc);
        let tosh_norm = encode_ac_request_packed(&tosh_req).expect("Toshiba 9B");
        assert_eq!(tosh_norm[2], 147); // 2 + 72*2 + 1
        tosh_req.turbo = true;
        let tosh_long = encode_ac_request_packed(&tosh_req).expect("Toshiba 10B Turbo");
        assert_eq!(tosh_long[2], 163); // 2 + 80*2 + 1

        // Fujitsu 16-byte LSB-first header 3324/1574 + short 7-byte Off
        let fuj_on =
            encode_ac_request_packed(&base_req(AcProtocol::FujitsuAc)).expect("Fujitsu 16B");
        assert_eq!(&fuj_on[3..5], &[3_324, 1_574]);
        assert_eq!(fuj_on[2], 259); // 2 + 128*2 + 1
        let mut fuj_off = base_req(AcProtocol::FujitsuAc);
        fuj_off.power = false;
        let fuj_off_pkt = encode_ac_request_packed(&fuj_off).expect("Fujitsu 7B Off");
        assert_eq!(fuj_off_pkt[2], 115); // 2 + 56*2 + 1

        // Kelvinator dual-block nibble checksum matches IRremoteESP8266 NormalSynthetic vector
        let kelv_sample = [0x19_u8, 0x0B, 0x80, 0x50, 0x00, 0x00, 0x00, 0xE0];
        assert_eq!(kelvinator_block_checksum(&kelv_sample), 0x0E);
        let kelv =
            encode_ac_request_packed(&base_req(AcProtocol::Kelvinator64)).expect("Kelvinator");
        assert_eq!(&kelv[3..5], &[9_010, 4_505]);
        assert_eq!(kelv[2], 279);
    }

    #[test]
    fn lg_and_lg2_eco_and_quiet_encode_documented_energy_control_frames() {
        // ESPHome climate_ir_lg CommandSys documented vectors:
        // COOL_ENERG_CTRL_80 = 0x88C7D00, 60 = 0x88C7E01, 40 = 0x88C8004, OFF = 0x88C7F02
        // QUIET_OUTDOOR_ON = 0x88CA60C, QUIET_OUTDOOR_OFF = 0x88CA70D
        let eco_80 = crate::encode_ac_state_v2_packed(
            0,
            true,
            24,
            0,
            0,
            AC_FLAG_ECO | AC_FLAG_DISPLAY_LED | (1 << 8),
            0,
            0,
            AcTrigger::Eco as i32,
        )
        .expect("LG Eco 80%");
        assert_eq!(eco_80[1], 0x88C_7D00_u32 as i32);
        assert_eq!(&eco_80[3..5], &[8_500, 4_250]);

        let eco_60 = crate::encode_ac_state_v2_packed(
            9,
            true,
            24,
            0,
            0,
            AC_FLAG_ECO | AC_FLAG_DISPLAY_LED | (2 << 8),
            0,
            0,
            AcTrigger::Eco as i32,
        )
        .expect("LG2 Eco 60%");
        assert_eq!(eco_60[1], 0x88C_7E01_u32 as i32);
        assert_eq!(&eco_60[3..5], &[3_200, 9_900]);

        let eco_40 = crate::encode_ac_state_v2_packed(
            0,
            true,
            24,
            0,
            0,
            AC_FLAG_ECO | (3 << 8),
            0,
            0,
            AcTrigger::Eco as i32,
        )
        .expect("LG Eco 40%");
        assert_eq!(eco_40[1], 0x88C_8004_u32 as i32);

        let eco_off = crate::encode_ac_state_v2_packed(
            0,
            true,
            24,
            0,
            0,
            AC_FLAG_DISPLAY_LED,
            0,
            0,
            AcTrigger::Eco as i32,
        )
        .expect("LG Eco OFF");
        assert_eq!(eco_off[1], 0x88C_7F02_u32 as i32);

        let quiet_on = crate::encode_ac_state_v2_packed(
            0,
            true,
            24,
            0,
            0,
            AC_FLAG_QUIET,
            0,
            0,
            AcTrigger::Quiet as i32,
        )
        .expect("LG Quiet ON");
        assert_eq!(quiet_on[1], 0x88C_A60C_u32 as i32);

        let quiet_off =
            crate::encode_ac_state_v2_packed(9, true, 24, 0, 0, 0, 0, 0, AcTrigger::Quiet as i32)
                .expect("LG2 Quiet OFF");
        assert_eq!(quiet_off[1], 0x88C_A70D_u32 as i32);

        // Power OFF + Eco must fail explicitly
        assert_eq!(
            crate::encode_ac_state_v2_packed(
                0,
                false,
                24,
                0,
                0,
                AC_FLAG_ECO,
                0,
                0,
                AcTrigger::Eco as i32,
            ),
            Err(ParseError::CommandOutOfRange)
        );

        // Legacy LG e-Saver toggle (id 15) emits documented 0x8810045 without leaking to other brands
        let esaver = crate::encode_ac_state_v2_packed(
            15,
            true,
            24,
            0,
            0,
            AC_FLAG_ECO,
            0,
            0,
            AcTrigger::Eco as i32,
        )
        .expect("LG e-Saver");
        assert_eq!(esaver[1], 0x881_0045_u32 as i32);
        assert_eq!(&esaver[3..5], &[8_500, 4_250]);

        let mut coolix = base_req(AcProtocol::Coolix24);
        coolix.eco = true;
        coolix.trigger = AcTrigger::Eco;
        let coolix_word = encode_ac_request_packed(&coolix).expect("Coolix Eco");
        assert_ne!(coolix_word[1], 0x88C_7D00_u32 as i32);
    }

    fn decode_samsung_ac_sections(timings: &[i32]) -> Result<Vec<[u8; 7]>, String> {
        if timings.len() < 2 + 115 {
            return Err(format!("too short: {}", timings.len()));
        }
        if timings[0] != 690 || timings[1] != 17_844 {
            return Err(format!("bad preamble: [{}, {}]", timings[0], timings[1]));
        }
        let mut idx = 2;
        let mut sections = Vec::new();
        while idx < timings.len() {
            if idx + 2 + 112 + 1 > timings.len() {
                return Err(format!(
                    "truncated section at idx={idx}, len={}",
                    timings.len()
                ));
            }
            if timings[idx] != 3_086 || timings[idx + 1] != 8_864 {
                return Err(format!(
                    "bad section header at idx={idx}: [{}, {}]",
                    timings[idx],
                    timings[idx + 1]
                ));
            }
            idx += 2;
            let mut sec = [0u8; 7];
            for byte in &mut sec {
                for bit in 0..8 {
                    let mark = timings[idx];
                    let space = timings[idx + 1];
                    if mark != 586 {
                        return Err(format!("bad bit mark {mark} at idx={idx}"));
                    }
                    match space {
                        1_432 => *byte |= 1 << bit,
                        436 => {}
                        other => return Err(format!("bad bit space {other} at idx={idx}")),
                    }
                    idx += 2;
                }
            }
            if timings[idx] != 586 {
                return Err(format!("bad footer mark {} at idx={idx}", timings[idx]));
            }
            idx += 1;
            let mut verify = sec;
            update_samsung_checksum(&mut verify);
            if verify != sec {
                return Err(format!(
                    "bad checksum: got {sec:02X?}, expected {verify:02X?}"
                ));
            }
            sections.push(sec);
            if idx < timings.len() {
                if timings[idx] != 2_886 {
                    return Err(format!("bad section gap {} at idx={idx}", timings[idx]));
                }
                idx += 1;
            }
        }
        Ok(sections)
    }

    fn samsung_req(
        power: bool,
        temp_c: u8,
        mode: AcMode,
        fan: AcFan,
        swing_v: bool,
        trigger: AcTrigger,
    ) -> AcRequest {
        AcRequest {
            protocol: AcProtocol::SamsungAc,
            power,
            temp_c,
            mode,
            fan,
            swing_v,
            swing_h: false,
            airflow: AcAirflow::Auto,
            timer_minutes: 0,
            sleep: false,
            turbo: false,
            eco: false,
            eco_level: 0,
            quiet: false,
            display_led: true,
            trigger,
        }
    }

    #[test]
    fn samsung_ac_extended_power_on_matches_irremote_esp8266_and_flipper_golden_vectors() {
        // IRremoteESP8266 IRSamsungAc::sendOn (21-byte, 349 pulses)
        let on_pkt = encode_ac_request_packed(&samsung_req(
            true,
            24,
            AcMode::Cool,
            AcFan::Auto,
            false,
            AcTrigger::PowerOn,
        ))
        .expect("Samsung PowerOn");
        assert_eq!(on_pkt[0], 38_000);
        assert_eq!(on_pkt[2], 349);
        let secs = decode_samsung_ac_sections(&on_pkt[3..]).expect("valid Samsung PowerOn frame");
        assert_eq!(
            secs,
            vec![
                [0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, 0xF0],
                [0x01, 0xD2, 0x0F, 0x00, 0x00, 0x00, 0x00],
                [0x01, 0xE2, 0xFE, 0x71, 0x80, 0x11, 0xF0],
            ]
        );

        // IRremoteESP8266 Issue1648 onState (25C Cool Low SwingOff)
        let i1648_on = encode_ac_request_packed(&samsung_req(
            true,
            25,
            AcMode::Cool,
            AcFan::Low,
            false,
            AcTrigger::PowerOn,
        ))
        .expect("Issue1648 on");
        assert_eq!(i1648_on[2], 349);
        assert_eq!(
            decode_samsung_ac_sections(&i1648_on[3..]).expect("valid Issue1648 on"),
            vec![
                [0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, 0xF0],
                [0x01, 0xD2, 0x0F, 0x00, 0x00, 0x00, 0x00],
                [0x01, 0xC2, 0xFE, 0x71, 0x90, 0x15, 0xF0],
            ]
        );

        // Bundled CC0 Flipper capture: samsung-ac-ar12k.ir POWER (24C Cool Auto SwingV)
        let ar12k_on = encode_ac_request_packed(&samsung_req(
            true,
            24,
            AcMode::Cool,
            AcFan::Auto,
            true,
            AcTrigger::PowerOn,
        ))
        .expect("AR12K on");
        assert_eq!(ar12k_on[2], 349);
        assert_eq!(
            decode_samsung_ac_sections(&ar12k_on[3..]).expect("valid AR12K on"),
            vec![
                [0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, 0xF0],
                [0x01, 0xD2, 0x0F, 0x00, 0x00, 0x00, 0x00],
                [0x01, 0x02, 0xAF, 0x71, 0x80, 0x11, 0xF0],
            ]
        );

        // Bundled CC0 Flipper capture: samsung-wind-free.ir POWER (24C Cool Med SwingOff)
        let wf_on = encode_ac_request_packed(&samsung_req(
            true,
            24,
            AcMode::Cool,
            AcFan::Medium,
            false,
            AcTrigger::PowerOn,
        ))
        .expect("Wind-Free on");
        assert_eq!(wf_on[2], 349);
        assert_eq!(
            decode_samsung_ac_sections(&wf_on[3..]).expect("valid Wind-Free on"),
            vec![
                [0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, 0xF0],
                [0x01, 0xD2, 0x0F, 0x00, 0x00, 0x00, 0x00],
                [0x01, 0xD2, 0xFE, 0x71, 0x80, 0x19, 0xF0],
            ]
        );
    }

    #[test]
    fn samsung_ac_extended_power_off_matches_irremote_esp8266_golden_vectors() {
        // IRremoteESP8266 IRSamsungAc::sendOff (21-byte, 349 pulses)
        let off_pkt = encode_ac_request_packed(&samsung_req(
            false,
            24,
            AcMode::Cool,
            AcFan::Auto,
            false,
            AcTrigger::PowerOff,
        ))
        .expect("Samsung PowerOff");
        assert_eq!(off_pkt[2], 349);
        assert_eq!(
            decode_samsung_ac_sections(&off_pkt[3..]).expect("valid Samsung PowerOff frame"),
            vec![
                [0x02, 0xB2, 0x0F, 0x00, 0x00, 0x00, 0xC0],
                [0x01, 0xD2, 0x0F, 0x00, 0x00, 0x00, 0x00],
                [0x01, 0x02, 0xFF, 0x71, 0x80, 0x11, 0xC0],
            ]
        );

        // IRremoteESP8266 Issue1648 expectedState (PowerOff 24C Cool Low SwingV)
        let i1648_off = encode_ac_request_packed(&samsung_req(
            false,
            24,
            AcMode::Cool,
            AcFan::Low,
            true,
            AcTrigger::PowerOff,
        ))
        .expect("Issue1648 off");
        assert_eq!(i1648_off[2], 349);
        assert_eq!(
            decode_samsung_ac_sections(&i1648_off[3..]).expect("valid Issue1648 off"),
            vec![
                [0x02, 0xB2, 0x0F, 0x00, 0x00, 0x00, 0xC0],
                [0x01, 0xD2, 0x0F, 0x00, 0x00, 0x00, 0x00],
                [0x01, 0x12, 0xAF, 0x71, 0x80, 0x15, 0xC0],
            ]
        );
    }

    #[test]
    fn samsung_ac_state_frames_special_modes_and_android_limits() {
        // IRremoteESP8266 DecodeHeatSample (14-byte, 233 pulses)
        let heat_pkt = encode_ac_request_packed(&samsung_req(
            true,
            17,
            AcMode::Heat,
            AcFan::Auto,
            true,
            AcTrigger::FullState,
        ))
        .expect("DecodeHeatSample");
        assert_eq!(heat_pkt[2], 233);
        assert_eq!(
            decode_samsung_ac_sections(&heat_pkt[3..]).expect("valid Heat state"),
            vec![
                [0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, 0xF0],
                [0x01, 0x02, 0xAF, 0x71, 0x10, 0x41, 0xF0],
            ]
        );

        // IRremoteESP8266 Issue734QuietSetting (14-byte, 233 pulses)
        let mut quiet_req = samsung_req(
            true,
            16,
            AcMode::Cool,
            AcFan::High,
            false,
            AcTrigger::FullState,
        );
        quiet_req.quiet = true;
        let quiet_pkt = encode_ac_request_packed(&quiet_req).expect("Quiet");
        assert_eq!(quiet_pkt[2], 233);
        assert_eq!(
            decode_samsung_ac_sections(&quiet_pkt[3..]).expect("valid Quiet state"),
            vec![
                [0x02, 0x82, 0x0F, 0x00, 0x00, 0x20, 0xF0],
                [0x01, 0xF2, 0xFE, 0x71, 0x00, 0x11, 0xF0],
            ]
        );

        // Auto mode forces Fan=Auto2 (6)
        let auto_pkt = encode_ac_request_packed(&samsung_req(
            true,
            25,
            AcMode::Auto,
            AcFan::Low,
            false,
            AcTrigger::FullState,
        ))
        .expect("Auto");
        let auto_secs = decode_samsung_ac_sections(&auto_pkt[3..]).expect("valid Auto state");
        assert_eq!((auto_secs[1][5] >> 1) & 0x07, 6);
        assert_eq!((auto_secs[1][5] >> 4) & 0x07, 0);

        // Turbo forces FanSpecial=0b011, Fan=Turbo(7), clears Quiet
        let mut turbo_req =
            samsung_req(true, 18, AcMode::Cool, AcFan::Low, false, AcTrigger::Turbo);
        turbo_req.turbo = true;
        turbo_req.quiet = true;
        let turbo_pkt = encode_ac_request_packed(&turbo_req).expect("Turbo");
        let turbo_secs = decode_samsung_ac_sections(&turbo_pkt[3..]).expect("valid Turbo state");
        assert_eq!(turbo_secs[0][5] & 0x20, 0);
        assert_eq!((turbo_secs[1][3] >> 1) & 0x07, 0b011);
        assert_eq!((turbo_secs[1][5] >> 1) & 0x07, 7);

        // Eco forces FanSpecial=0b111, Fan=Auto(0), SwingV=true
        let mut eco_req = samsung_req(true, 24, AcMode::Cool, AcFan::High, false, AcTrigger::Eco);
        eco_req.eco = true;
        let eco_pkt = encode_ac_request_packed(&eco_req).expect("Eco");
        let eco_secs = decode_samsung_ac_sections(&eco_pkt[3..]).expect("valid Eco state");
        assert_eq!((eco_secs[1][3] >> 1) & 0x07, 0b111);
        assert_eq!((eco_secs[1][5] >> 1) & 0x07, 0);
        assert_eq!((eco_secs[1][2] >> 4) & 0x07, 0b010);

        // Sleep trigger emits 21-byte extended frame with Sleep5 and Sleep12
        let mut sleep_req =
            samsung_req(true, 24, AcMode::Cool, AcFan::Auto, false, AcTrigger::Sleep);
        sleep_req.sleep = true;
        let sleep_pkt = encode_ac_request_packed(&sleep_req).expect("Sleep");
        assert_eq!(sleep_pkt[2], 349);
        let sleep_secs = decode_samsung_ac_sections(&sleep_pkt[3..]).expect("valid Sleep frame");
        assert_ne!(sleep_secs[0][5] & (1 << 4), 0);
        assert_ne!(sleep_secs[1][5] & (1 << 3), 0);

        // Bounds & Android ConsumerIrManager limits
        assert_eq!(
            encode_ac_request_packed(&samsung_req(
                true,
                15,
                AcMode::Cool,
                AcFan::Auto,
                false,
                AcTrigger::PowerOn,
            )),
            Err(ParseError::CommandOutOfRange)
        );
        assert_eq!(
            encode_ac_request_packed(&samsung_req(
                true,
                31,
                AcMode::Cool,
                AcFan::Auto,
                false,
                AcTrigger::PowerOn,
            )),
            Err(ParseError::CommandOutOfRange)
        );
        for pkt in [&sleep_pkt, &heat_pkt] {
            let timings = &pkt[3..];
            assert!(timings.len() <= crate::MAX_TIMINGS);
            assert!(timings.iter().all(|&p| p > 0));
            let total_us: i64 = timings.iter().map(|&p| i64::from(p)).sum();
            assert!(
                total_us < 2_000_000,
                "duration {total_us} us exceeds 2s Android limit"
            );
        }
    }

    #[test]
    fn coolix_24bit_emits_two_burst_199_pulse_frame_matching_samsung_tshqburn_and_irremote_esp8266()
    {
        // Cool 24C Auto -> 0xB2_BF40 (complemented bytes: B2 4D BF 40 40 BF, matches SmartIR #1405/#1410)
        let on_req = AcRequest {
            protocol: AcProtocol::Coolix24,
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
            eco_level: 0,
            quiet: false,
            display_led: true,
            trigger: AcTrigger::PowerOn,
        };
        let on_pkt = encode_ac_request_packed(&on_req).expect("Coolix24 Cool 24C Auto");
        assert_eq!(on_pkt[0], 38_000);
        assert_eq!(on_pkt[1], 0xB2_BF40_u32 as i32);
        assert_eq!(on_pkt[2], 199);
        let t = &on_pkt[3..];
        assert_eq!(&t[0..2], &[4_692, 4_416]);
        assert_eq!(t[99], 5_244);
        assert_eq!(&t[0..99], &t[100..199]);
        assert!(t.iter().all(|&p| p > 0));
        let total_us: i64 = t.iter().map(|&p| i64::from(p)).sum();
        assert!(total_us < 200_000, "duration {total_us} us too long");

        // Power OFF -> 0xB2_7BE0 (B2 4D 7B 84 E0 1F)
        let mut off_req = on_req;
        off_req.power = false;
        off_req.trigger = AcTrigger::PowerOff;
        let off_pkt = encode_ac_request_packed(&off_req).expect("Coolix24 PowerOff");
        assert_eq!(off_pkt[1], 0xB2_7BE0_u32 as i32);
        assert_eq!(off_pkt[2], 199);
        assert_eq!(off_pkt[3 + 99], 5_244);
        assert_eq!(&off_pkt[3..3 + 99], &off_pkt[3 + 100..3 + 199]);
    }
}
