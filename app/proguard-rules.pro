# Project-specific R8/ProGuard rules can be added here.

# JSch instantiates negotiated algorithms by class name from its internal config.
# Keep only the implementations used by NyaTerm's Android SSH profile.
# Session performs that reflective construction. Several JSch implementation
# classes (including DHEC256) are package-private, so Session must not be
# repackaged by R8 or reflective construction fails with IllegalAccessException.
-keep,allowoptimization class com.jcraft.jsch.Session { *; }

# User-auth implementations are also resolved from JSch's string config.
-keep class com.jcraft.jsch.UserAuthNone { *; }
-keep class com.jcraft.jsch.UserAuthPassword { *; }
-keep class com.jcraft.jsch.UserAuthKeyboardInteractive { *; }
-keep class com.jcraft.jsch.UserAuthPublicKey { *; }
-keep class com.jcraft.jsch.DH25519 { *; }
-keep class com.jcraft.jsch.DHEC256 { *; }
-keep class com.jcraft.jsch.DHEC384 { *; }
-keep class com.jcraft.jsch.DHEC521 { *; }
-keep class com.jcraft.jsch.DHG14256 { *; }
-keep class com.jcraft.jsch.DHG16 { *; }
-keep class com.jcraft.jsch.DHG18 { *; }
-keep class com.jcraft.jsch.jce.** { *; }

# Android selects JSch's lightweight BC EdDSA/XDH implementations by string name.
# These are not JCA providers; preserving them keeps Ed25519 authentication and
# Curve25519 key exchange available in minified builds.
-keep class com.jcraft.jsch.bc.SignatureEd25519 { *; }
-keep class com.jcraft.jsch.bc.SignatureEd448 { *; }
-keep class com.jcraft.jsch.bc.KeyPairGenEdDSA { *; }
-keep class com.jcraft.jsch.bc.XDH { *; }

# These integrations are optional in the upstream JSch artifact and are not
# bundled as providers by NyaTerm Android.
-dontwarn com.sun.jna.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.bouncycastle.**
-dontwarn org.ietf.jgss.**
-dontwarn org.newsclub.net.unix.**
-dontwarn org.slf4j.**
