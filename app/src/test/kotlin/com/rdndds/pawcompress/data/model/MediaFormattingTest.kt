package com.rdndds.pawcompress.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaFormattingTest {
  @Test
  fun formatBytes_handlesBoundariesAndUnits() {
    assertEquals("0 B", formatBytes(0L))
    assertEquals("0 B", formatBytes(-1024L))
    assertEquals("1 KB", formatBytes(1024L))
    assertEquals("512 KB", formatBytes(512L * 1024L))
    assertEquals("1.0 MB", formatBytes(1024L * 1024L))
    assertEquals("40.0 MB", formatBytes(40L * 1024L * 1024L))
    assertEquals("1.50 GB", formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
  }

  @Test
  fun formatDurationMs_handlesSecondsMinutesAndHours() {
    assertEquals("0:00", formatDurationMs(0L))
    assertEquals("0:00", formatDurationMs(-5000L))
    assertEquals("0:08", formatDurationMs(8_000L))
    assertEquals("1:05", formatDurationMs(65_000L))
    assertEquals("1:02:03", formatDurationMs(3_723_000L))
  }
}
