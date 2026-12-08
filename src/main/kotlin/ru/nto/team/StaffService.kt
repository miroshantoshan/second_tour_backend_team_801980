package ru.nto.team

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class StaffService(private val staff: StaffRepository) {
    @Transactional(readOnly = true)
    fun profile(code: String): ProfileDto = ProfileDto(requireStaff(code).fullName)

    fun requireStaff(code: String): Staff {
        if (!CODE_PATTERN.matches(code)) throw ApiException(400, "Invalid code format")
        return staff.findByCode(code) ?: throw ApiException(401, "Unauthorized")
    }

    private companion object {
        val CODE_PATTERN = Regex("[A-Za-z0-9]{4}")
    }
}
