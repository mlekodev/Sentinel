# Removes library code Sentinel never uses, so the jar fits SpigotMC's upload limit.
# Bundled libraries also get short names; Sentinel's own classes and API keep theirs.
# A short package: the zip stores it twice for each of about 2900 classes.
-repackageclasses sentinel.lib
-allowaccessmodification
-adaptresourcefilecontents META-INF/services/*
-adaptresourcefilenames META-INF/services/*
-dontoptimize
-dontnote
-dontwarn
-ignorewarnings
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod,Exceptions,Record,PermittedSubclasses,NestHost,NestMembers

# Sentinel itself: commands, events, the config classes Configurate fills by reflection, and the public API.
-keep class io.github.mlekodev.sentinel.spigot.** { *; }
-keep class io.github.mlekodev.sentinel.common.** { *; }
-keep class io.github.mlekodev.sentinel.api.** { *; }
# Line numbers are left out: they apply to every library too and cost about 0.4 MB.

# Found through META-INF/services or by name.
-keep interface io.github.mlekodev.sentinel.libs.slf4j.spi.SLF4JServiceProvider { *; }
-keep interface io.github.mlekodev.sentinel.libs.configurate.loader.ConfigurationFormat { *; }
-keep class * implements io.github.mlekodev.sentinel.libs.configurate.loader.ConfigurationFormat { *; }
-keep class * implements io.github.mlekodev.sentinel.libs.slf4j.spi.SLF4JServiceProvider { *; }
# PacketEvents looks up Adventure's classes, methods and constructors by name, so Adventure keeps all its names.
-keepnames class io.github.mlekodev.sentinel.libs.kyori.** { *; }
-keep class io.github.mlekodev.sentinel.libs.kyori.**.*Impl { <init>(...); }
-keep class io.github.mlekodev.sentinel.libs.kyori.**.*Provider* { *; }
-keep class io.github.mlekodev.sentinel.libs.kyori.adventure.text.event.DataComponentValueConver** { *; }
-keep class io.github.mlekodev.sentinel.libs.kyori.adventure.nbt.BinaryTagType* { *; }
-keep class io.github.mlekodev.sentinel.libs.bstats.** { *; }

-keepclassmembers enum * {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
# Bukkit calls these by reflection.
-keepclassmembers class * {
    @org.bukkit.event.EventHandler <methods>;
}
