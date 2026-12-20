package com.example

import com.example.ai.LocalMathHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LocalMathHelperTest {

  @Test
  fun `evaluates arithmetic and operator precedence offline`() {
    val res = LocalMathHelper.evaluate("(450 * 12) + 1800")
    assertEquals("7200", res.formatted)
  }

  @Test
  fun `evaluates percentage expressions`() {
    assertEquals("450", LocalMathHelper.evaluate("18% of 2500").formatted)
    assertEquals("2832", LocalMathHelper.evaluate("2400 + 18%").formatted)
    assertEquals("10625", LocalMathHelper.evaluate("12500 - 15%").formatted)
  }

  @Test
  fun `extracts direct math queries and ignores phone numbers and dates`() {
    val math = LocalMathHelper.tryExtractAndEvaluate("Calculate 3640 / 7")
    assertNotNull(math)
    assertEquals("520", math?.formatted)

    assertNull(LocalMathHelper.tryExtractAndEvaluate("+919876543210"))
    assertNull(LocalMathHelper.tryExtractAndEvaluate("2026-12-19"))
  }

  @Test(expected = IllegalArgumentException::class)
  fun `division by zero is rejected safely`() {
    LocalMathHelper.evaluate("10 / 0")
  }
}
