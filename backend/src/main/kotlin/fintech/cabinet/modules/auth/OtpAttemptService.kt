package fintech.cabinet.modules.auth

import fintech.cabinet.db.repositories.OtpCodeRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Счётчик неудачных попыток OTP. REQUIRES_NEW: инкремент коммитится в отдельной
 * транзакции и не откатывается вместе с откатом verifyOtp (иначе счётчик терялся бы
 * на каждом rollback после invalid_otp).
 */
@Service
class OtpAttemptService(
    private val otpCodeRepository: OtpCodeRepository,
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun incrementAttempts(
        userId: UUID,
        purpose: String,
    ) {
        otpCodeRepository.findLastForUser(userId, purpose).ifPresent { otp ->
            otp.attempts += 1
            otpCodeRepository.save(otp)
        }
    }
}
