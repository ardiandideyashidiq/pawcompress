package com.rdndds.pawcompress.engine.photo

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoCompressionConfigTest {
  @Test
  fun savedPercent_handlesEdgeCasesDeterministically() {
    val zeroOriginal = PhotoCompressionResult("a", "b", 0L, 500L, 100, 100, PhotoOutputFormat.JPEG)
    val largerOutput = PhotoCompressionResult("a", "b", 1000L, 1200L, 100, 100, PhotoOutputFormat.PNG)
    val normal = PhotoCompressionResult("a", "b", 1_600_000L, 347_000L, 800, 600, PhotoOutputFormat.JPEG)

    assertEquals(0, zeroOriginal.savedPercent)
    assertEquals(0, largerOutput.savedPercent)
    assertEquals(78, normal.savedPercent)
  }
}
