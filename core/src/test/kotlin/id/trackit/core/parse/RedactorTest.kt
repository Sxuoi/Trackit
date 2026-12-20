package id.trackit.core.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

// All redaction fixtures are synthetic.
class RedactorTest {
    @Test fun codesAndPins() {
        for (text in listOf(
            "Kode OTP 123456", "123456 is your verification code", "PIN Anda: 123456",
            "Kode verifikasi 123456. Jangan berikan kepada siapa pun.", "123456", "OTP 123 456",
            "PIN 1234", "Kode akses 12345678", "Your verification code is A12B34"
        )) {
            assertFalse(Redactor.redact(text).any(Char::isDigit))
        }
    }

    @Test fun onlyLastFourRemain() {
        assertEquals(
            "Rekening ****7890, kartu ****1234, HP ****8765.",
            Redactor.redact("Rekening 1234567890, kartu 5555-6666-7777-1234, HP +62 812 3456 8765.")
        )
        assertEquals("ke ****0987", Redactor.redact("ke 1234560987"))
    }

    @Test fun preservesCurrencyAndDatesEvenInSensitiveMessages() {
        val details = "Rp. 1.500.000,50 IDR 38,000.00 Rp\u00a012345678 pada 21-01-2026 " +
            "14:30:15 2026/12/19 19.12.2026 08.15 WIB 19 Desember 2026 Dec 19, 2026"
        assertEquals("OTP **** $details", Redactor.redact("OTP 187634 $details"))
    }

    @Test fun adjacentNumbersAndDates() {
        assertEquals(
            "****4567 19/12/2026 10:30 Rp 10000000",
            Redactor.redact("081234567 19/12/2026 10:30 Rp 10000000")
        )
    }

    @Test fun idempotent() {
        val text = Redactor.redact("Transfer Rp10.000 ke 1234567890 pada 11/11/2026")
        assertEquals(text, Redactor.redact(text))
    }
}
