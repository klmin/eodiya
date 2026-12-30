package com.klmin.eodiya.testing

import com.sun.net.httpserver.HttpExchange

/** 가짜 서비스(HttpServer)의 JSON 답. body 가 null 이면 본문 없이 답한다. */
fun HttpExchange.answer(status: Int, body: String? = null) {
    responseHeaders.add("Content-Type", "application/json")
    sendResponseHeaders(status, body?.toByteArray()?.size?.toLong() ?: -1)
    responseBody.use { stream -> body?.let { stream.write(it.toByteArray()) } }
}
