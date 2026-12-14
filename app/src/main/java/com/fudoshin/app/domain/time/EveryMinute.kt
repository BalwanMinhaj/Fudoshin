package com.fudoshin.app.domain.time

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Emits at once and then every minute, so times left and statuses move on while shown. */
fun everyMinute(): Flow<Unit> = flow {
    while (true) {
        emit(Unit)
        delay(MILLIS_PER_MINUTE)
    }
}
