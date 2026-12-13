package com.microide.core.common.result

import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AppResultTest {

    private val notFound = AppError.NotFound("project", "42")

    @Test
    fun mapTransformsSuccessAndKeepsFailure() {
        assertEquals(AppResult.success(4), AppResult.success(2).map { it * 2 })
        val failure: AppResult<Int> = AppResult.failure(notFound)
        assertEquals(failure, failure.map { it * 2 })
    }

    @Test
    fun flatMapShortCircuitsOnFailure() {
        var called = false
        val result: AppResult<Int> = AppResult.failure(notFound)
        val chained = result.flatMap { called = true; AppResult.success(it + 1) }
        assertTrue(chained.isFailure)
        assertTrue(!called)
        assertEquals(AppResult.success(3), AppResult.success(2).flatMap { AppResult.success(it + 1) })
    }

    @Test
    fun accessorsReturnValueOrError() {
        assertEquals(5, AppResult.success(5).getOrNull())
        assertNull(AppResult.success(5).errorOrNull())
        val failure: AppResult<Int> = AppResult.failure(notFound)
        assertNull(failure.getOrNull())
        assertSame(notFound, failure.errorOrNull())
        assertEquals(-1, failure.getOrElse { -1 })
    }

    @Test
    fun mapErrorOnlyTouchesFailure() {
        val conflict = AppError.Conflict("file")
        val failure: AppResult<Int> = AppResult.failure(notFound)
        assertSame(conflict, failure.mapError { conflict }.errorOrNull())
        assertEquals(AppResult.success(1), AppResult.success(1).mapError { conflict })
    }

    @Test
    fun appResultOfCatchesExceptionsAsUnexpected() {
        val boom = IllegalStateException("boom")
        val result = appResultOf { throw boom }
        val error = assertIs<AppError.Unexpected>(result.errorOrNull())
        assertSame(boom, error.cause)
    }

    @Test
    fun appResultOfUnwrapsAppErrorException() {
        val result = appResultOf { throw AppErrorException(notFound) }
        assertSame(notFound, result.errorOrNull())
    }

    @Test
    fun appResultOfRethrowsCancellation() {
        assertFailsWith<CancellationException> {
            appResultOf { throw CancellationException("cancelled") }
        }
    }

    @Test
    fun errorMapperChainFallsBackOnlyForUnexpected() {
        val ioMapper = ErrorMapper { t ->
            if (t is IllegalArgumentException) AppError.Storage(StorageKind.IO, t) else AppError.Unexpected(t)
        }
        val chain = ioMapper then ErrorMapper.Default
        assertIs<AppError.Storage>(chain.map(IllegalArgumentException()))
        assertSame(notFound, chain.map(AppErrorException(notFound)))
        assertIs<AppError.Unexpected>(chain.map(IllegalStateException()))
    }

    @Test
    fun errorCodesAreStable() {
        assertEquals("validation.name_empty", AppError.Validation("name", "name_empty").code)
        assertEquals("not_found.project", notFound.code)
        assertEquals("storage.no_space", AppError.Storage(StorageKind.NO_SPACE).code)
        assertEquals("network.offline", AppError.Network(NetworkKind.OFFLINE).code)
        assertEquals("device.permission_denied", AppError.Device(DeviceKind.PERMISSION_DENIED).code)
        assertEquals("unsupported.usb_upload", AppError.Unsupported("usb_upload").code)
        assertEquals("unexpected", AppError.Unexpected().code)
    }
}
