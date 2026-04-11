package com.example.frontend.parser

import com.example.frontend.models.ButtonUIComponent
import com.example.frontend.models.NavigatePayload
import com.example.frontend.models.SectionUIComponent
import com.example.frontend.models.SpacerUIComponent
import com.example.frontend.models.TextUIComponent
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SDUIParserTest {

    @Test
    fun `parseScreen - valid JSON returns Success`() {
        val json = minimalScreenJson()
        val result = SDUIParser.parseScreen(json)
        assertTrue("Expected Success, got: $result", result is ParseResult.Success)
    }

    @Test
    fun `parseScreen - malformed JSON returns Failure`() {
        val result = SDUIParser.parseScreen("{ not valid json }")
        assertTrue(result is ParseResult.Failure)
    }

    @Test
    fun `parseScreen - empty string returns Failure`() {
        val result = SDUIParser.parseScreen("")
        assertTrue(result is ParseResult.Failure)
    }

    @Test
    fun `parseScreen - unknown fields are ignored (forward compat)`() {
        val json = """
        {
          "schema_version": "2.1.0",
          "request_id": "req_001",
          "screen_id": "home",
          "ttl_seconds": 300,
          "future_field_v3": "this should be ignored",
          "metadata": {
            "user_id": "u1",
            "generated_at": "2024-01-01T00:00:00Z",
            "new_field_in_v3": true
          },
          "screen": {
            "type": "container",
            "id": "root",
            "version": 1,
            "unknown_future_prop": [1, 2, 3]
          }
        }
        """.trimIndent()

        val result = SDUIParser.parseScreen(json)
        assertTrue(
            "Unknown fields must not crash parser. Got: $result",
            result is ParseResult.Success
        )
    }

    @Test
    fun `parseScreen - nested children are recursively parsed`() {
        val json = """
        {
          "schema_version": "2.1.0",
          "request_id": "req_001",
          "screen_id": "home",
          "ttl_seconds": 300,
          "metadata": { "user_id": "u1", "generated_at": "2024-01-01T00:00:00Z" },
          "screen": {
            "type": "container",
            "id": "root",
            "version": 1,
            "children": [
              {
                "type": "section",
                "id": "sec1",
                "version": 1,
                "children": [
                  {
                    "type": "text",
                    "id": "txt1",
                    "version": 1,
                    "content": "Hello",
                    "text_style": "body"
                  }
                ]
              }
            ]
          }
        }
        """.trimIndent()

        val result = SDUIParser.parseScreen(json)
        assertTrue(result is ParseResult.Success)
        val screen = (result as ParseResult.Success).data
        assertEquals(1, screen.screen.children.size)
        val section = screen.screen.children[0]
        assertTrue(section is SectionUIComponent)
        assertEquals(1, section.children.size)
        val text = section.children[0]
        assertTrue(text is TextUIComponent)
        assertEquals("txt1", text.id)
        assertEquals("Hello", (text as TextUIComponent).content)
    }

    @Test
    fun `parseScreen - action is parsed correctly`() {
        val json = """
        {
          "schema_version": "2.1.0",
          "request_id": "req_001",
          "screen_id": "home",
          "ttl_seconds": 300,
          "metadata": { "user_id": "u1", "generated_at": "2024-01-01T00:00:00Z" },
          "screen": {
            "type": "button",
            "id": "btn1",
            "version": 1,
            "label": "Play",
            "variant": "primary",
            "action": {
              "type": "navigate",
              "payload": { "route": "/player/c1", "transition": "slide" }
            }
          }
        }
        """.trimIndent()

        val result = SDUIParser.parseScreen(json)
        assertTrue(result is ParseResult.Success)
        val screen = (result as ParseResult.Success).data
        assertTrue(screen.screen is ButtonUIComponent)
        assertNotNull(screen.screen.action)
        assertEquals("navigate", screen.screen.action!!.type)
    }

    @Test
    fun `parseScreen - fallback component is parsed`() {
        val json = """
        {
          "schema_version": "2.1.0",
          "request_id": "req_001",
          "screen_id": "home",
          "ttl_seconds": 300,
          "metadata": { "user_id": "u1", "generated_at": "2024-01-01T00:00:00Z" },
          "screen": {
            "type": "card",
            "id": "card1",
            "version": 1,
            "fallback": {
              "type": "spacer",
              "id": "card1_fallback",
              "version": 1
            }
          }
        }
        """.trimIndent()

        val result = SDUIParser.parseScreen(json)
        assertTrue(result is ParseResult.Success)
        val screen = (result as ParseResult.Success).data
        assertNotNull(screen.screen.fallback)
        assertTrue(screen.screen.fallback is SpacerUIComponent)
    }

    @Test
    fun `decodeActionPayload - NavigatePayload decoded correctly`() {
        val payload = buildJsonObject {
            put("route", "/detail/content_001")
            put("transition", "slide")
        }
        val decoded = SDUIParser.decodeActionPayload<NavigatePayload>(payload)
        assertNotNull(decoded)
        assertEquals("/detail/content_001", decoded!!.route)
        assertEquals("slide", decoded.transition)
        assertTrue(decoded.params.isEmpty())
    }

    @Test
    fun `decodeActionPayload - NavigatePayload with params`() {
        val payload = buildJsonObject {
            put("route", "/player/{contentId}")
            put("params", buildJsonObject { put("contentId", "c123") })
        }
        val decoded = SDUIParser.decodeActionPayload<NavigatePayload>(payload)
        assertNotNull(decoded)
        assertEquals("c123", decoded!!.params["contentId"])
    }

    @Test
    fun `decodeActionPayload - null payload returns null`() {
        val decoded = SDUIParser.decodeActionPayload<NavigatePayload>(null)
        assertNull(decoded)
    }

    @Test
    fun `ParseResult map - transforms Success value`() {
        val result: ParseResult<Int> = ParseResult.Success(5)
        val mapped = result.map { it * 2 }
        assertTrue(mapped is ParseResult.Success)
        assertEquals(10, (mapped as ParseResult.Success).data)
    }

    @Test
    fun `ParseResult map - does not transform Failure`() {
        val result: ParseResult<Int> = ParseResult.Failure(ParseError.MalformedSchema("bad"))
        val mapped = result.map { it * 2 }
        assertTrue(mapped is ParseResult.Failure)
    }

    @Test
    fun `ParseResult getOrNull - Success returns value`() {
        val result: ParseResult<String> = ParseResult.Success("hello")
        assertEquals("hello", result.getOrNull())
    }

    @Test
    fun `ParseResult getOrNull - Failure returns null`() {
        val result: ParseResult<String> = ParseResult.Failure(ParseError.MalformedSchema("err"))
        assertNull(result.getOrNull())
    }

    private fun minimalScreenJson(): String = """
    {
      "schema_version": "2.1.0",
      "request_id": "req_test",
      "screen_id": "home",
      "ttl_seconds": 300,
      "metadata": {
        "user_id": "u_test",
        "generated_at": "2024-01-01T00:00:00Z"
      },
      "screen": {
        "type": "container",
        "id": "home_screen",
        "version": 1
      }
    }
    """.trimIndent()
}
