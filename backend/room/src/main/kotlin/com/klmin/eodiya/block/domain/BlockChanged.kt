package com.klmin.eodiya.block.domain

/** 차단했거나 풀었다. 바꾸는 트랜잭션 안에서 나온다. */
data class BlockChanged(val block: Block)
