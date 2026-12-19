package com.zhenzhi.quakesense.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** CSV 转义单测：确保含逗号/引号/换行的字段不破坏列结构。 */
class CsvEscapeTest {

    @Test
    fun `普通字段原样`() {
        assertEquals("四川省雅安市", csvEscape("四川省雅安市"))
        assertEquals("4.2", csvEscape("4.2"))
    }

    @Test
    fun `含逗号加引号`() {
        assertEquals("\"a,b\"", csvEscape("a,b"))
    }

    @Test
    fun `含引号则double`() {
        assertEquals("\"a\"\"b\"", csvEscape("a\"b"))
    }

    @Test
    fun `含逗号和引号都处理`() {
        assertEquals("\"a,\"\"b\"\"\"", csvEscape("a,\"b\""))
    }

    @Test
    fun `含换行加引号`() {
        assertEquals("\"a\nb\"", csvEscape("a\nb"))
    }
}
