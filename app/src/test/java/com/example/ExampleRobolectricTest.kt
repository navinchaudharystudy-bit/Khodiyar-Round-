package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.GeminiWildlifeAnalyzer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    assertEquals("ખોડિયાર રાઉન્ડ", appName)
  }

  @Test
  fun `direct gemini rest request and gujarati observation parser work cleanly`() {
    val reqJson = JSONObject(
      GeminiWildlifeAnalyzer.buildRequestJson(
        base64Jpeg = "AQIDBA==",
        additionalContext = "ખોડિયાર નાકા પાસે",
        categoryHint = "વૃક્ષો"
      )
    )
    val parts = reqJson.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
    assertEquals("image/jpeg", parts.getJSONObject(0).getJSONObject("inlineData").getString("mimeType"))
    assertEquals("AQIDBA==", parts.getJSONObject(0).getJSONObject("inlineData").getString("data"))
    assertTrue(parts.getJSONObject(1).getString("text").contains("ખોડિયાર નાકા પાસે"))

    val fakeApiBody = """
      {
        "candidates": [{
          "content": {
            "parts": [{
              "text": "{\"categoryCode\":\"TREES\",\"probableSpecies\":\"સાગ\",\"scientificName\":\"Tectona grandis\",\"visibleFeatures\":\"મોટા પાન અને ખરબચડી છાલ\",\"confidenceLevel\":\"ઊંચો વિશ્વાસ\",\"furtherInspectionSuggestions\":\"થડનો ઘેરાવો નોંધો\"}"
            }]
          }
        }]
      }
    """.trimIndent()

    val candidateText = GeminiWildlifeAnalyzer.extractCandidateText(fakeApiBody)
    val obs = GeminiWildlifeAnalyzer.parseObservationJson(candidateText)
    assertEquals("TREES", obs.categoryCode)
    assertEquals("સાગ", obs.probableSpecies)
    assertEquals("Tectona grandis", obs.scientificName)
    assertEquals("ઊંચો વિશ્વાસ", obs.confidenceLevel)
  }
}
