
plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

if (System.getenv("VERSION").isNullOrBlank()) {
    version = "1.1.1"
}
