package com.rajkiran20.agymeter

import com.rajkiran20.agymeter.model.QuotaBucketId
import com.rajkiran20.agymeter.service.AgyQuotaParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class AgyQuotaParserTest {

    @Test
    fun `parses official agy usage json envelope for Gemini and Claude-OpenAI`() {
        val sampleJson = """
            {
              "command": {
                "data": {
                  "groups": [
                    {
                      "name": "Gemini Models",
                      "buckets": [
                        {
                          "id": "gemini-5h",
                          "window": "5h",
                          "remaining_fraction": 0.72,
                          "reset_time": "2026-12-25T03:15:00Z"
                        },
                        {
                          "id": "gemini-weekly",
                          "window": "weekly",
                          "remaining_fraction": 0.854,
                          "reset_time": "2026-12-30T18:30:00Z"
                        }
                      ]
                    },
                    {
                      "name": "Claude and GPT models",
                      "buckets": [
                        {
                          "id": "claude-5h",
                          "window": "5h",
                          "remaining_fraction": 0.18,
                          "reset_time": "2026-12-25T01:00:00Z"
                        },
                        {
                          "id": "claude-weekly",
                          "window": "weekly",
                          "remaining_fraction": 0.41,
                          "reset_time": "2026-12-29T12:00:00Z"
                        }
                      ]
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val snapshot = AgyQuotaParser.parse(sampleJson, fetchedAtEpochMs = 1_700_000_000_000L)

        assertEquals(72, snapshot.bucket(QuotaBucketId.GEMINI_5H).remainingPercent)
        assertEquals(85, snapshot.bucket(QuotaBucketId.GEMINI_WEEKLY).remainingPercent)
        assertEquals(18, snapshot.bucket(QuotaBucketId.CLAUDE_OPENAI_5H).remainingPercent)
        assertEquals(41, snapshot.bucket(QuotaBucketId.CLAUDE_OPENAI_WEEKLY).remainingPercent)
        assertNotNull(snapshot.bucket(QuotaBucketId.GEMINI_5H).resetAtEpochMs)
        assertEquals(QuotaBucketId.CLAUDE_OPENAI_5H, snapshot.lowestKnownBucket()?.id)
    }

    @Test
    fun `parses camelCase aliases with leading cli noise`() {
        val noisy = """
            [info] fetching quota...
            {"groups":[{"name":"Gemini","buckets":[{"window":"five_hour","remainingFraction":0.05,"resetTime":"2026-12-25T00:00:00Z"}]}]}
        """.trimIndent()

        val snapshot = AgyQuotaParser.parse(noisy)
        assertEquals(5, snapshot.bucket(QuotaBucketId.GEMINI_5H).remainingPercent)
    }
}
