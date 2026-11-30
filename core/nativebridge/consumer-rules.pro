-keep,allowoptimization class com.remoteplus.core.nativebridge.NativeBridge {
    private native int nativeAbiVersion();
    private native int[] nativeDecodeIrProfile(byte[]);
    private native int[] nativeEncodeManualSignal(int, int, int, int, int[]);
    private native int[] nativeEncodeAcState(int, boolean, int, int, int, boolean);
    private native int nativeTuyaCrc32(byte[]);
    private native int[] nativeValidateTuya55aaFrame(byte[]);
}
