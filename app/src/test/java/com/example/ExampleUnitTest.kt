package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testLegitimateStudentNamesAreAccepted() {
    val validNames = listOf(
      "Aman Deep",
      "Priya Sharma",
      "Harpreet Singh",
      "Siddhartha Roy",
      "Diksha Verma",
      "Vikram Rathore",
      "Simranjit Kaur",
      "Aditya Raj"
    )
    for (name in validNames) {
      val result = com.example.util.NameSafetyValidator.validate(name)
      assertTrue("Name '$name' should be valid, but got: ${result.errorMessage}", result.isValid)
    }
  }

  @Test
  fun testInappropriateSexualAndBodyPartNamesAreRejected() {
    val rejectedNames = listOf(
      "Sexy Boy",
      "Lund Master",
      "Pornstar22",
      "Boobs Lover",
      "Gaand King",
      "Pussy Cat",
      "Asshole",
      "Dickhead",
      "Chutiya Learner",
      "Nude Pic",
      "S e x",
      "P0rn",
      "Bhosdike",
      "Chudai King"
    )
    for (name in rejectedNames) {
      val result = com.example.util.NameSafetyValidator.validate(name)
      assertFalse("Inappropriate name '$name' should be rejected", result.isValid)
      assertNotNull(result.errorMessage)
    }
  }
}
