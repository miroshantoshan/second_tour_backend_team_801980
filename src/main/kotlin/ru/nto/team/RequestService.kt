package ru.nto.team

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Service
class RequestService(
    private val staffService: StaffService,
    private val requests: PassRequestRepository,
    private val clock: Clock,
) {
    @Transactional(readOnly = true)
    fun list(code: String, status: String?): List<RequestListDto> {
        val host = staffService.requireStaff(code)
        val selected = if (status == null) {
            requests.findByHostIdOrderByValidFromAscIdAsc(host.id)
        } else {
            val parsed = RequestStatus.entries.firstOrNull { it.name == status }
                ?: throw ApiException(400, "Invalid status")
            requests.findByHostIdAndStatusOrderByValidFromAscIdAsc(host.id, parsed)
        }
        return selected.map { it.toListDto() }
    }

    @Transactional(readOnly = true)
    fun details(code: String, id: Long): RequestDetailsDto {
        val host = staffService.requireStaff(code)
        return owned(id, host.id).toDetailsDto()
    }

    @Transactional
    fun create(code: String, body: CreateRequestBody): RequestDetailsDto {
        val host = staffService.requireStaff(code)
        val now = LocalDateTime.ofInstant(clock.instant(), MOSCOW)
        val valid = RequestValidation.create(body, now)
        val duplicates = requests.countOverlapping(
            host.id, valid.phone, ACTIVE_STATUSES, valid.validFrom, valid.validTo,
        )
        if (duplicates > 0) throw ApiException(409, "Duplicate request")
        val timestamp = now.truncatedTo(ChronoUnit.SECONDS)
        val request = PassRequest(
            host = host,
            fullName = valid.fullName,
            phone = valid.phone,
            organization = valid.organization,
            purpose = valid.purpose,
            validFrom = valid.validFrom,
            validTo = valid.validTo,
            status = RequestStatus.PENDING,
            comment = null,
            createdAt = timestamp,
            updatedAt = timestamp,
        )
        return requests.save(request).toDetailsDto()
    }

    @Transactional
    fun cancel(code: String, id: Long): RequestDetailsDto {
        val host = staffService.requireStaff(code)
        val request = owned(id, host.id)
        if (request.status != RequestStatus.PENDING) throw ApiException(409, "Invalid status transition")
        request.status = RequestStatus.CANCELLED
        request.updatedAt = currentTimestamp()
        return requests.save(request).toDetailsDto()
    }

    @Transactional
    fun decide(id: Long, body: DecisionBody): RequestDetailsDto {
        val request = requests.findById(id).orElseThrow { ApiException(404, "Request not found") }
        val decision = RequestValidation.decision(body)
        if (request.status != RequestStatus.PENDING) throw ApiException(409, "Invalid status transition")
        request.status = decision.status
        request.comment = decision.comment
        request.updatedAt = currentTimestamp()
        return requests.save(request).toDetailsDto()
    }

    private fun owned(id: Long, hostId: Long): PassRequest =
        requests.findByIdAndHostId(id, hostId) ?: throw ApiException(404, "Request not found")

    private fun currentTimestamp(): LocalDateTime =
        LocalDateTime.ofInstant(clock.instant(), MOSCOW).truncatedTo(ChronoUnit.SECONDS)

    private companion object {
        val MOSCOW: ZoneId = ZoneId.of("Europe/Moscow")
        val ACTIVE_STATUSES = setOf(RequestStatus.PENDING, RequestStatus.APPROVED)
    }
}
