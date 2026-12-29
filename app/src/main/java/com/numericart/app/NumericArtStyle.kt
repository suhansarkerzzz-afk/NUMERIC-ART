package com.numericart.app

enum class NumericArtStyle(
    val title: String,
    val romantic: Boolean,
    val glyphs: String,
    val red: Int,
    val green: Int,
    val blue: Int
) {
    BINARY_PORTRAIT("Binary Portrait", false, "01", 92, 72, 210),
    MATRIX_RAIN("Matrix Rain", false, "0123456789", 55, 230, 120),
    NEON_GLOW("Neon Glow", false, "0123456789", 70, 190, 255),
    ASCII_ART("ASCII Art", false, ".:-=+*#%@", 190, 205, 230),
    GLITCH_EFFECT("Glitch Effect", false, "01<>/\\|", 255, 70, 150),
    PARTICLE_FLOW("Particle Flow", false, ".*+x", 120, 170, 255),
    HEART_PARTICLES("Heart Particles", true, "♥♡·", 255, 75, 135),
    NEON_LOVE("Neon Love", true, "♥LOVE", 255, 70, 190),
    ROSE_RAIN("Rose Rain", true, "❀✿·", 245, 90, 145),
    LOVE_GLOW("Love Glow", true, "LOVE♡", 245, 115, 205),
    BINARY_LOVE("Binary Love", true, "01♥", 255, 85, 160),
    ROMANTIC_CINEMA("Romantic Cinema", true, "♥·✦", 255, 165, 190)
}
