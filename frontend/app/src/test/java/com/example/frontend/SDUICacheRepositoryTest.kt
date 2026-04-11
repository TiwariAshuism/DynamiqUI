package com.example.frontend

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.lang.Thread.sleep

// ─────────────────────────────────────────────
// SDUICache Tests
// ─────────────────────────────────────────────

class SDUICacheTest {

    private lateinit var cache: SDUICache

    @Before
    fun setup() {
        cache = SDUICache(maxSize = 5)
    }

    @Test
    fun `get - returns null for missing key`() {
        assertNull(cache.get("missing_key"))
    }

    @Test
    fun `put and get - returns stored value`() {
        cache.put("key1", """{"data":"value"}""", ttlMs = 10_000)
        assertEquals("""{"data":"value"}""", cache.get("key1"))
    }

    @Test
    fun `get - returns null after TTL expires`() {
        cache.put("expiring_key", "data", ttlMs = 50) // 50ms TTL
        sleep(100) // wait for expiry
        assertNull(cache.get("expiring_key"))
    }

    @Test
    fun `get - returns value before TTL expires`() {
        cache.put("fresh_key", "fresh_data", ttlMs = 10_000)
        assertEquals("fresh_data", cache.get("fresh_key"))
    }

    @Test
    fun `invalidate - removes key`() {
        cache.put("to_remove", "data", ttlMs = 10_000)
        cache.invalidate("to_remove")
        assertNull(cache.get("to_remove"))
    }

    @Test
    fun `clear - removes all keys`() {
        cache.put("k1", "v1", ttlMs = 10_000)
        cache.put("k2", "v2", ttlMs = 10_000)
        cache.clear()
        assertNull(cache.get("k1"))
        assertNull(cache.get("k2"))
    }

    @Test
    fun `lru eviction - evicts oldest when over capacity`() {
        val cache = SDUICache(maxSize = 3)
        cache.put("k1", "v1", 10_000)
        cache.put("k2", "v2", 10_000)
        cache.put("k3", "v3", 10_000)
        // k1 was LRU — adding k4 should evict it
        cache.put("k4", "v4", 10_000)
        assertNull("k1 should have been evicted", cache.get("k1"))
        assertNotNull(cache.get("k4"))
    }

    @Test
    fun `put - overwrites existing key`() {
        cache.put("dup", "first", 10_000)
        cache.put("dup", "second", 10_000)
        assertEquals("second", cache.get("dup"))
    }

    @Test
    fun `thread safety - concurrent puts and gets do not throw`() {
        val threads = (1..10).map { i ->
            Thread {
                cache.put("key_$i", "value_$i", 10_000)
                cache.get("key_$i")
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        // If we get here without ConcurrentModificationException, the test passes
    }
}

// ─────────────────────────────────────────────
// SDUIRepository Tests
// ─────────────────────────────────────────────

@OptIn(ExperimentalCoroutinesApi::class)
class SDUIRepositoryTest {

    private lateinit var mockApiService: BFFApiService
    private lateinit var cache: SDUICache
    private lateinit var repository: SDUIRepository

    private val validJson = """
    {
      "schema_version": "2.1.0",
      "request_id": "req_test",
      "screen_id": "home",
      "ttl_seconds": 300,
      "metadata": { "user_id": "user_xyz", "generated_at": "2024-01-01T00:00:00Z" },
      "screen": { "type": "container", "id": "home_screen", "version": 1 }
    }
    """.trimIndent()

    @Before
    fun setup() {
        mockApiService = mockk()
        cache = SDUICache(maxSize = 10)
        repository = SDUIRepository(mockApiService, cache)
    }

    @Test
    fun `getHomeScreen - network success - returns screen`() = runTest {
        val mockBody = mockk<ResponseBody>()
        every { mockBody.string() } returns validJson

        coEvery {
            mockApiService.getHomeScreen(any(), any(), any(), any())
        } returns Response.success(mockBody)

        val result = repository.getHomeScreen()
        assertTrue(result.isSuccess)
        assertEquals("home", result.getOrThrow().screenId)
    }

    @Test
    fun `getHomeScreen - cache hit - does not call network`() = runTest {
        // Populate cache manually
        cache.put("screen:home:user_xyz", validJson, ttlMs = 60_000)

        val result = repository.getHomeScreen()
        assertTrue(result.isSuccess)

        // Network should NOT have been called
        coVerify(exactly = 0) {
            mockApiService.getHomeScreen(any(), any(), any(), any())
        }
    }

    @Test
    fun `getHomeScreen - network error - returns failure`() = runTest {
        coEvery {
            mockApiService.getHomeScreen(any(), any(), any(), any())
        } throws Exception("Connection refused")

        val result = repository.getHomeScreen()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Connection refused") == true)
    }

    @Test
    fun `getHomeScreen - http error status - returns failure`() = runTest {
        coEvery {
            mockApiService.getHomeScreen(any(), any(), any(), any())
        } returns Response.error(500, mockk(relaxed = true))

        val result = repository.getHomeScreen()
        assertTrue(result.isFailure)
    }

    @Test
    fun `getHomeScreen - malformed JSON from network - returns failure`() = runTest {
        val mockBody = mockk<ResponseBody>()
        every { mockBody.string() } returns "{ this is not valid json }"

        coEvery {
            mockApiService.getHomeScreen(any(), any(), any(), any())
        } returns Response.success(mockBody)

        val result = repository.getHomeScreen()
        assertTrue("Malformed JSON must return failure", result.isFailure)
    }

    @Test
    fun `getHomeScreen - successful response is cached`() = runTest {
        val mockBody = mockk<ResponseBody>()
        every { mockBody.string() } returns validJson
        coEvery {
            mockApiService.getHomeScreen(any(), any(), any(), any())
        } returns Response.success(mockBody)

        // First call - hits network
        repository.getHomeScreen()

        // Second call - should hit cache, not network
        repository.getHomeScreen()

        // Network called only once
        coVerify(exactly = 1) {
            mockApiService.getHomeScreen(any(), any(), any(), any())
        }
    }
}
