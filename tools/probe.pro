# Used only by tools/r8-probe.sh: keep the probe's entry point, and don't fail on Android-only references.
-keep class dev.autumn852.kit.core.probe.ClaudeProbe { public static void main(java.lang.String[]); }
-ignorewarnings
-dontwarn **
