package com.rdndds.pawcompress.engine.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoBitrateCalculatorTest {
  @Test
  fun hevcPreset_reducesBitrateBy40PercentComparedToH264() {
    val h264Config =
      VideoCompressionConfig(
        mode = VideoCompressionMode.PRESET,
        preset = VideoPreset.HIGH_1080P,
        codec = VideoCodecOption.H264,
      )
    val hevcConfig = h264Config.copy(codec = VideoCodecOption.HEVC)

    val (h264Height, h264Bitrate) = VideoBitrateCalculator.resolveTargetParams(1080, 20_000L, h264Config)
    val (hevcHeight, hevcBitrate) = VideoBitrateCalculator.resolveTargetParams(1080, 20_000L, hevcConfig)

    assertEquals(1080, h264Height)
    assertEquals(1080, hevcHeight)
    assertEquals(3_000_000, h264Bitrate)
    assertEquals(1_800_000, hevcBitrate)
  }

  @Test
  fun presetResolution_neverUpscalesSmallerSourceVideo() {
    val config =
      VideoCompressionConfig(
        mode = VideoCompressionMode.PRESET,
        preset = VideoPreset.HIGH_1080P,
      )
    val (targetHeight, _) = VideoBitrateCalculator.resolveTargetParams(480, 15_000L, config)
    assertEquals(480, targetHeight)
  }

  @Test
  fun targetSizeBitrate_allocatesMoreVideoBitsWhenAudioIsRemoved() {
    val withAudio = VideoBitrateCalculator.computeTargetSizeBitrate(10, 60_000L, removeAudio = false)
    val muted = VideoBitrateCalculator.computeTargetSizeBitrate(10, 60_000L, removeAudio = true)

    assertTrue("Muted video should have higher video bitrate budget", muted > withAudio)
    assertEquals(128_000, muted - withAudio)
  }

  @Test
  fun targetSizeBitrate_clampsWithinSafeBounds() {
    val tiny = VideoBitrateCalculator.computeTargetSizeBitrate(1, 3_600_000L, removeAudio = false)
    val huge = VideoBitrateCalculator.computeTargetSizeBitrate(500, 1_000L, removeAudio = true)

    assertEquals(250_000, tiny)
    assertEquals(15_000_000, huge)
  }

  @Test
  fun savedPercent_clampsInvalidAndOversizedResults() {
    assertEquals(0, VideoCompressionResult("a", "b", 0L, 100L).savedPercent)
    assertEquals(0, VideoCompressionResult("a", "b", 100L, 150L).savedPercent)
    assertEquals(75, VideoCompressionResult("a", "b", 1000L, 250L).savedPercent)
  }
}
