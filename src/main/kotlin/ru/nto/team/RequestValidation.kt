package ru.nto.team

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

internal data class ValidatedCreate(
    val fullName: String,
    val phone: String,
    val organization: String?,
    val purpose: String,
    val validFrom: LocalDateTime,
    val validTo: LocalDateTime,
)

internal data class ValidatedDecision(val status: RequestStatus, val comment: String?)

object RequestValidation {
    private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}")
    private val dateFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss")
        .withResolverStyle(ResolverStyle.STRICT)
    private val phonePattern = Regex("\\+7[0-9]{10}")

    internal fun create(body: CreateRequestBody, now: LocalDateTime): ValidatedCreate {
        val errors = linkedMapOf<String, String>()
        val fullName = body.fullName?.trim().orEmpty()
        val phone = body.phone?.trim().orEmpty()
        val organization = body.organization?.trim()?.takeIf { it.isNotEmpty() }
        val purpose = body.purpose?.trim().orEmpty()
        val validFrom = parseDate(body.validFrom)
        val validTo = parseDate(body.validTo)

        if (fullName.length !in 5..150) errors["fullName"] = "Must contain 5 to 150 characters"
        if (!phonePattern.matches(phone)) errors["phone"] = "Invalid phone"
        if (organization != null && organization.length > 150) errors["organization"] = "Too long"
        if (purpose.length !in 5..200) errors["purpose"] = "Must contain 5 to 200 characters"
        if (validFrom == null) {
            errors["validFrom"] = "Invalid date and time"
        } else if (validFrom.isBefore(now)) {
            errors["validFrom"] = "Must not be in the past"
        }
        if (validTo == null) {
            errors["validTo"] = "Invalid date and time"
        } else if (validFrom != null &&
            (!validTo.isAfter(validFrom) || validTo.toLocalDate() != validFrom.toLocalDate())) {
            errors["validTo"] = "Must be later on the same day"
        }
        if (errors.isNotEmpty()) throw FieldValidationException(errors)
        return ValidatedCreate(fullName, phone, organization, purpose, validFrom!!, validTo!!)
    }

    internal fun decision(body: DecisionBody): ValidatedDecision {
        val status = when (body.status?.trim()) {
            "APPROVED" -> RequestStatus.APPROVED
            "REJECTED" -> RequestStatus.REJECTED
            else -> throw FieldValidationException(mapOf("status" to "Invalid target status"))
        }
        if (status == RequestStatus.APPROVED) return ValidatedDecision(status, null)
        val comment = body.comment?.trim()
        if (comment == null || comment.length !in 1..500) {
            throw FieldValidationException(mapOf("comment" to "Must contain 1 to 500 characters"))
        }
        return ValidatedDecision(status, comment)
    }

    private fun parseDate(raw: String?): LocalDateTime? {
        val value = raw?.trim() ?: return null
        if (!datePattern.matches(value)) return null
        return try {
            LocalDateTime.parse(value, dateFormatter).takeIf { it.year >= 1 }
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
