package com.ventjournal.core.reply

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KindWordsClientTest {
    private lateinit var server: MockWebServer

    @Before fun start() { server = MockWebServer(); server.start() }
    @After fun stop() { server.shutdown() }

    private fun client(key: String? = "sk-test") =
        KindWordsClient(baseUrl = server.url("/").toString().trimEnd('/'), apiKey = { key }, maxRetries = 0)

    private fun ok(text: String) = MockResponse().setHeader("content-type", "application/json").setBody(
        """{"id":"msg_1","type":"message","role":"assistant","model":"${KindWordsClient.MODEL}",
           "content":[{"type":"thinking","thinking":"","signature":"sig"},{"type":"text","text":"$text"}],
           "stop_reason":"end_turn","stop_sequence":null,
           "usage":{"input_tokens":10,"output_tokens":5}}"""
    )

    private fun err(code: Int, type: String, msg: String) = MockResponse().setResponseCode(code)
        .setHeader("content-type", "application/json")
        .setBody("""{"type":"error","error":{"type":"$type","message":"$msg"}}""")

    private fun errorOf(r: Result<String>) = (r.exceptionOrNull() as KindWordsException).error

    @Test fun sends_one_message_with_system_prompt_and_entry() = runTest {
        server.enqueue(ok("You're carrying a lot."))
        client().reply("Today was really hard.")
        val req = server.takeRequest()
        assertEquals("/v1/messages", req.path)
        val keyHeader = req.getHeader("x-api-key") ?: req.getHeader("Authorization")?.removePrefix("Bearer ")
        assertEquals("sk-test", keyHeader)
        assertTrue(req.getHeader("anthropic-version") != null)
        val body = Json.parseToJsonElement(req.body.readUtf8()).jsonObject
        assertEquals(KindWordsClient.MODEL, body["model"]!!.jsonPrimitive.content)
        assertEquals(KindWordsClient.MAX_TOKENS, body["max_tokens"]!!.jsonPrimitive.long)
        assertTrue(body["system"].toString().contains("warm, caring friend"))
        val messages = body["messages"]!!.jsonArray
        assertEquals(1, messages.size)
        assertEquals("user", messages[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertTrue(messages[0].toString().contains("Today was really hard."))
        assertEquals("low", body["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
    }

    @Test fun returns_text_of_first_text_block() = runTest {
        server.enqueue(ok("You're carrying a lot."))
        assertEquals("You're carrying a lot.", client().reply("hi").getOrThrow())
    }

    @Test fun no_key_returns_NoKey_without_network_call() = runTest {
        assertEquals(KindWordsError.NoKey, errorOf(client(key = null).reply("hi")))
        assertEquals(KindWordsError.NoKey, errorOf(client(key = "  ").reply("hi")))
        assertEquals(0, server.requestCount)
    }

    @Test fun status_401_maps_to_Rejected() = runTest {
        server.enqueue(err(401, "authentication_error", "invalid x-api-key"))
        assertEquals(KindWordsError.Rejected, errorOf(client().reply("hi")))
    }

    @Test fun low_credit_maps_to_OutOfCredit() = runTest {
        server.enqueue(err(400, "invalid_request_error", "Your credit balance is too low to access the Anthropic API."))
        assertEquals(KindWordsError.OutOfCredit, errorOf(client().reply("hi")))
    }

    @Test fun dropped_connection_maps_to_Network() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(KindWordsError.Network, errorOf(client().reply("hi")))
    }

    @Test fun server_error_maps_to_Other() = runTest {
        server.enqueue(err(500, "api_error", "boom"))
        assertEquals(KindWordsError.Other, errorOf(client().reply("hi")))
    }

    @Test fun refusal_maps_to_Other() = runTest {
        server.enqueue(MockResponse().setHeader("content-type", "application/json").setBody(
            """{"id":"msg_1","type":"message","role":"assistant","model":"${KindWordsClient.MODEL}",
               "content":[],"stop_reason":"refusal","stop_sequence":null,
               "usage":{"input_tokens":10,"output_tokens":0}}"""))
        assertEquals(KindWordsError.Other, errorOf(client().reply("hi")))
    }
}
