package com.klmin.eodiya.common.error

import java.time.Duration

// 횟수 제한을 넘음 -> 429 와 Retry-After
class TooManyRequestsException(val retryAfter: Duration) : RuntimeException("too many requests")
