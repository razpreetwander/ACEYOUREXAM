package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AceYourExam", appName)
  }

  @Test
  fun testUnityAdManagerConfiguration() {
    val manager = com.example.util.UnityAdManager
    org.junit.Assert.assertNotNull(manager)
    org.junit.Assert.assertEquals("800433592", com.example.util.UnityAdManager.GAME_ID)
    org.junit.Assert.assertEquals("BP_Rewarded_Android", com.example.util.UnityAdManager.REWARDED_ID)
    org.junit.Assert.assertEquals("BP_Interstitial_Android", com.example.util.UnityAdManager.INTERSTITIAL_ID)
    org.junit.Assert.assertFalse(com.example.util.UnityAdManager.TEST_MODE)
  }
}
