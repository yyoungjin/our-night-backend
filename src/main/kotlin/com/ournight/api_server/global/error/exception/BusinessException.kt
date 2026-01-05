package com.ournight.api_server.global.error.exception

import com.ournight.api_server.global.error.ErrorCode

class BusinessException(
	val errorCode: ErrorCode,
	message: String? = null
) : RuntimeException(message ?: errorCode.message) {
	
	constructor(errorCode: ErrorCode, message: String, cause: Throwable) : this(errorCode, message) {
		initCause(cause)
	}
}

