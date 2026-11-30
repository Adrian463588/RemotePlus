use jni_sys::{JNI_TRUE, JNIEnv, jboolean, jbyte, jbyteArray, jint, jintArray, jobject, jsize};
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::ptr::null_mut;

// The JVM looks up this exact symbol for the Kotlin object's instance method.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeAbiVersion(
    _env: *mut JNIEnv,
    _instance: jobject,
) -> jint {
    ir_core::ABI_VERSION
}

/// Decodes a Flipper v1 IR byte buffer into a packed integer array for `NativeBridge`.
///
/// # Safety
/// `env` must be a valid JNI environment pointer for the calling thread, and `input`
/// must either be null or a valid JNI `jbyteArray` reference managed by that environment.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeDecodeIrProfile(
    env: *mut JNIEnv,
    _instance: jobject,
    input: jbyteArray,
) -> jintArray {
    catch_unwind(AssertUnwindSafe(|| unsafe {
        decode_profile_jni(env, input)
    }))
    .unwrap_or(null_mut())
}

/// Encodes a manual IR lab signal or raw pulse train into `[carrier_hz, len, ...timings_us]`.
///
/// # Safety
/// `env` must be a valid JNI environment pointer, and `raw_timings` must be null or a valid `jintArray`.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeManualSignal(
    env: *mut JNIEnv,
    _instance: jobject,
    protocol_id: jint,
    carrier_hz: jint,
    address: jint,
    command: jint,
    raw_timings: jintArray,
) -> jintArray {
    catch_unwind(AssertUnwindSafe(|| unsafe {
        encode_manual_jni(env, protocol_id, carrier_hz, address, command, raw_timings)
    }))
    .unwrap_or(null_mut())
}

/// Encodes an AC full-state command into `[carrier_hz, packet_word, len, ...timings_us]`.
///
/// # Safety
/// `env` must be a valid JNI environment pointer for the calling thread.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeAcState(
    env: *mut JNIEnv,
    _instance: jobject,
    protocol_id: jint,
    power: jboolean,
    temp_c: jint,
    mode_id: jint,
    fan_id: jint,
    swing: jboolean,
) -> jintArray {
    catch_unwind(AssertUnwindSafe(|| unsafe {
        encode_ac_jni(env, protocol_id, power, temp_c, mode_id, fan_id, swing)
    }))
    .unwrap_or(null_mut())
}

/// Encodes extended AC full-state command across all supported AC protocols.
///
/// # Safety
/// `env` must be a valid JNI environment pointer for the calling thread.
#[unsafe(no_mangle)]
#[allow(clippy::too_many_arguments)]
pub unsafe extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeAcStateV2(
    env: *mut JNIEnv,
    _instance: jobject,
    protocol_id: jint,
    power: jboolean,
    temp_c: jint,
    mode_id: jint,
    fan_id: jint,
    flags: jint,
    airflow_id: jint,
    timer_minutes: jint,
    trigger_id: jint,
) -> jintArray {
    catch_unwind(AssertUnwindSafe(|| unsafe {
        encode_ac_v2_jni(
            env,
            protocol_id,
            power,
            temp_c,
            mode_id,
            fan_id,
            flags,
            airflow_id,
            timer_minutes,
            trigger_id,
        )
    }))
    .unwrap_or(null_mut())
}

/// Computes IEEE 802.3 CRC-32 for a Tuya packet slice (`0` on null/error input).
///
/// # Safety
/// `env` must be a valid JNI environment pointer and `data` must be null or a valid `jbyteArray`.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeTuyaCrc32(
    env: *mut JNIEnv,
    _instance: jobject,
    data: jbyteArray,
) -> jint {
    catch_unwind(AssertUnwindSafe(|| unsafe { tuya_crc32_jni(env, data) })).unwrap_or(0)
}

/// Validates a Tuya `0x000055AA` frame and returns `[seq, cmd, returnCode, payloadOffset, payloadLen]`,
/// or `null` on invalid prefix/suffix/length/CRC.
///
/// # Safety
/// `env` must be a valid JNI environment pointer and `frame` must be null or a valid `jbyteArray`.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeValidateTuya55aaFrame(
    env: *mut JNIEnv,
    _instance: jobject,
    frame: jbyteArray,
) -> jintArray {
    catch_unwind(AssertUnwindSafe(|| unsafe {
        validate_tuya_frame_jni(env, frame)
    }))
    .unwrap_or(null_mut())
}

/// Encodes UTF-8 Pronto Hex bytes into `[carrier_hz, len, ...timings_us]`, or `null` on invalid input.
///
/// # Safety
/// `env` must be a valid JNI environment pointer and `pronto_utf8` must be null or a valid `jbyteArray`.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeProntoHex(
    env: *mut JNIEnv,
    _instance: jobject,
    pronto_utf8: jbyteArray,
) -> jintArray {
    catch_unwind(AssertUnwindSafe(|| unsafe {
        encode_pronto_jni(env, pronto_utf8)
    }))
    .unwrap_or(null_mut())
}

unsafe fn write_i32_array(env: *mut JNIEnv, values: &[i32]) -> jintArray {
    if env.is_null() {
        return null_mut();
    }
    let table = unsafe { *env };
    if table.is_null() {
        return null_mut();
    }
    let funcs = unsafe { &*table };
    let (
        Some(new_int_array),
        Some(set_int_region),
        Some(exception_check),
        Some(exception_clear),
        Some(delete_local_ref),
    ) = (
        funcs.NewIntArray,
        funcs.SetIntArrayRegion,
        funcs.ExceptionCheck,
        funcs.ExceptionClear,
        funcs.DeleteLocalRef,
    )
    else {
        return null_mut();
    };
    let Ok(out_len) = jsize::try_from(values.len()) else {
        return null_mut();
    };
    let out_array = unsafe { new_int_array(env, out_len) };
    if out_array.is_null() {
        unsafe {
            if exception_check(env) == JNI_TRUE {
                exception_clear(env);
            }
        }
        return null_mut();
    }
    unsafe {
        set_int_region(env, out_array, 0, out_len, values.as_ptr().cast::<jint>());
        if exception_check(env) == JNI_TRUE {
            exception_clear(env);
            delete_local_ref(env, out_array);
            return null_mut();
        }
    }
    out_array
}

unsafe fn decode_profile_jni(env: *mut JNIEnv, input: jbyteArray) -> jintArray {
    if env.is_null() || input.is_null() {
        return null_mut();
    }
    let table = unsafe { *env };
    if table.is_null() {
        return null_mut();
    }
    let funcs = unsafe { &*table };
    let (Some(get_array_len), Some(get_byte_region), Some(exception_check), Some(exception_clear)) = (
        funcs.GetArrayLength,
        funcs.GetByteArrayRegion,
        funcs.ExceptionCheck,
        funcs.ExceptionClear,
    ) else {
        return null_mut();
    };

    let len = unsafe { get_array_len(env, input) };
    if len <= 0 || len as usize > ir_core::MAX_PROFILE_BYTES {
        return null_mut();
    }

    let mut bytes = vec![0_u8; len as usize];
    unsafe {
        get_byte_region(env, input, 0, len, bytes.as_mut_ptr().cast::<jbyte>());
        if exception_check(env) == JNI_TRUE {
            exception_clear(env);
            return null_mut();
        }
    }

    let Ok(packed) = ir_core::decode_flipper_ir_packed(&bytes) else {
        return null_mut();
    };
    unsafe { write_i32_array(env, &packed) }
}

unsafe fn encode_manual_jni(
    env: *mut JNIEnv,
    protocol_id: jint,
    carrier_hz: jint,
    address: jint,
    command: jint,
    raw_timings: jintArray,
) -> jintArray {
    if env.is_null() {
        return null_mut();
    }
    let raw = if raw_timings.is_null() {
        Vec::new()
    } else {
        let table = unsafe { *env };
        if table.is_null() {
            return null_mut();
        }
        let funcs = unsafe { &*table };
        let (
            Some(get_array_len),
            Some(get_int_region),
            Some(exception_check),
            Some(exception_clear),
        ) = (
            funcs.GetArrayLength,
            funcs.GetIntArrayRegion,
            funcs.ExceptionCheck,
            funcs.ExceptionClear,
        )
        else {
            return null_mut();
        };
        let len = unsafe { get_array_len(env, raw_timings) };
        if len < 0 || len as usize > ir_core::MAX_TIMINGS {
            return null_mut();
        }
        let mut buf = vec![0_i32; len as usize];
        if len > 0 {
            unsafe {
                get_int_region(env, raw_timings, 0, len, buf.as_mut_ptr().cast::<jint>());
                if exception_check(env) == JNI_TRUE {
                    exception_clear(env);
                    return null_mut();
                }
            }
        }
        buf
    };
    let Ok(packed) = ir_core::encode_manual_packed(protocol_id, carrier_hz, address, command, &raw)
    else {
        return null_mut();
    };
    unsafe { write_i32_array(env, &packed) }
}

unsafe fn encode_ac_jni(
    env: *mut JNIEnv,
    protocol_id: jint,
    power: jboolean,
    temp_c: jint,
    mode_id: jint,
    fan_id: jint,
    swing: jboolean,
) -> jintArray {
    if env.is_null() {
        return null_mut();
    }
    let Ok(packed) = ir_core::encode_ac_state_packed(
        protocol_id,
        power == JNI_TRUE,
        temp_c,
        mode_id,
        fan_id,
        swing == JNI_TRUE,
    ) else {
        return null_mut();
    };
    unsafe { write_i32_array(env, &packed) }
}

#[allow(clippy::too_many_arguments)]
unsafe fn encode_ac_v2_jni(
    env: *mut JNIEnv,
    protocol_id: jint,
    power: jboolean,
    temp_c: jint,
    mode_id: jint,
    fan_id: jint,
    flags: jint,
    airflow_id: jint,
    timer_minutes: jint,
    trigger_id: jint,
) -> jintArray {
    if env.is_null() {
        return null_mut();
    }
    let Ok(packed) = ir_core::encode_ac_state_v2_packed(
        protocol_id,
        power == JNI_TRUE,
        temp_c,
        mode_id,
        fan_id,
        flags,
        airflow_id,
        timer_minutes,
        trigger_id,
    ) else {
        return null_mut();
    };
    unsafe { write_i32_array(env, &packed) }
}

unsafe fn read_jbyte_array(env: *mut JNIEnv, array: jbyteArray, max_len: usize) -> Option<Vec<u8>> {
    if env.is_null() || array.is_null() {
        return None;
    }
    let table = unsafe { *env };
    if table.is_null() {
        return None;
    }
    let funcs = unsafe { &*table };
    let (Some(get_len), Some(get_region), Some(exc_check), Some(exc_clear)) = (
        funcs.GetArrayLength,
        funcs.GetByteArrayRegion,
        funcs.ExceptionCheck,
        funcs.ExceptionClear,
    ) else {
        return None;
    };
    let len = unsafe { get_len(env, array) };
    if len < 0 || len as usize > max_len {
        return None;
    }
    let mut buf = vec![0_u8; len as usize];
    if len > 0 {
        unsafe {
            get_region(env, array, 0, len, buf.as_mut_ptr().cast::<jbyte>());
            if exc_check(env) == JNI_TRUE {
                exc_clear(env);
                return None;
            }
        }
    }
    Some(buf)
}

unsafe fn tuya_crc32_jni(env: *mut JNIEnv, data: jbyteArray) -> jint {
    let Some(bytes) =
        (unsafe { read_jbyte_array(env, data, ir_core::iot_codec::MAX_TUYA_FRAME_BYTES) })
    else {
        return 0;
    };
    ir_core::iot_codec::crc32_ieee(&bytes) as jint
}

unsafe fn validate_tuya_frame_jni(env: *mut JNIEnv, frame: jbyteArray) -> jintArray {
    let Some(bytes) =
        (unsafe { read_jbyte_array(env, frame, ir_core::iot_codec::MAX_TUYA_FRAME_BYTES) })
    else {
        return null_mut();
    };
    let Ok(hdr) = ir_core::iot_codec::validate_tuya_55aa_frame(&bytes) else {
        return null_mut();
    };
    let out = [
        hdr.sequence as jint,
        hdr.command as jint,
        hdr.return_code as jint,
        hdr.payload_offset as jint,
        hdr.payload_len as jint,
    ];
    unsafe { write_i32_array(env, &out) }
}

unsafe fn encode_pronto_jni(env: *mut JNIEnv, pronto_utf8: jbyteArray) -> jintArray {
    let Some(bytes) = (unsafe { read_jbyte_array(env, pronto_utf8, 32_768) }) else {
        return null_mut();
    };
    let Ok(text) = std::str::from_utf8(&bytes) else {
        return null_mut();
    };
    let Ok((carrier_hz, timings)) = ir_core::encode_pronto_hex(text) else {
        return null_mut();
    };
    let mut out = Vec::with_capacity(2 + timings.len());
    out.push(carrier_hz as jint);
    out.push(timings.len() as jint);
    out.extend_from_slice(&timings);
    unsafe { write_i32_array(env, &out) }
}

#[cfg(test)]
mod tests {
    use super::{
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeAbiVersion,
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeDecodeIrProfile,
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeAcState,
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeAcStateV2,
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeManualSignal,
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeProntoHex,
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeTuyaCrc32,
        Java_com_remoteplus_core_nativebridge_NativeBridge_nativeValidateTuya55aaFrame,
    };
    use jni_sys::JNI_TRUE;
    use std::ptr::null_mut;

    #[test]
    fn exports_version_one_to_the_android_bridge() {
        assert_eq!(
            Java_com_remoteplus_core_nativebridge_NativeBridge_nativeAbiVersion(
                null_mut(),
                null_mut(),
            ),
            1,
        );
    }

    #[test]
    fn null_jni_pointers_return_null_without_panicking() {
        unsafe {
            assert!(
                Java_com_remoteplus_core_nativebridge_NativeBridge_nativeDecodeIrProfile(
                    null_mut(),
                    null_mut(),
                    null_mut(),
                )
                .is_null()
            );
            assert!(
                Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeManualSignal(
                    null_mut(),
                    null_mut(),
                    0,
                    38_000,
                    0,
                    0,
                    null_mut(),
                )
                .is_null()
            );
            assert!(
                Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeAcState(
                    null_mut(),
                    null_mut(),
                    0,
                    JNI_TRUE,
                    24,
                    0,
                    0,
                    0,
                )
                .is_null()
            );
            assert!(
                Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeAcStateV2(
                    null_mut(),
                    null_mut(),
                    0,
                    JNI_TRUE,
                    24,
                    0,
                    0,
                    0,
                    0,
                    0,
                    0,
                )
                .is_null()
            );
            assert_eq!(
                Java_com_remoteplus_core_nativebridge_NativeBridge_nativeTuyaCrc32(
                    null_mut(),
                    null_mut(),
                    null_mut(),
                ),
                0
            );
            assert!(
                Java_com_remoteplus_core_nativebridge_NativeBridge_nativeValidateTuya55aaFrame(
                    null_mut(),
                    null_mut(),
                    null_mut(),
                )
                .is_null()
            );
            assert!(
                Java_com_remoteplus_core_nativebridge_NativeBridge_nativeEncodeProntoHex(
                    null_mut(),
                    null_mut(),
                    null_mut(),
                )
                .is_null()
            );
        }
    }

    #[test]
    fn encodes_all_sprint06_ac_and_manual_protocol_ids_cleanly() {
        for proto_id in 0..=14 {
            let packed = ir_core::encode_ac_state_v2_packed(proto_id, true, 24, 0, 0, 0, 0, 0, 0)
                .expect("AC protocol must encode");
            assert_eq!(packed[0], 38_000);
            assert!(packed[2] > 20 && packed[2] <= ir_core::MAX_TIMINGS as i32);
        }
        for manual_id in [0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12, 13, 14, 15, 16] {
            let packed = ir_core::encode_manual_packed(manual_id, 0, 0x05, 0x12, &[])
                .expect("Manual protocol must encode");
            assert!(packed[0] >= 36_000);
            assert_eq!(packed[1] as usize + 2, packed.len());
        }
    }
}
