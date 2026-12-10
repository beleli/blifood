package br.com.blifood.core.log

import br.com.blifood.core.log.Loggable.LogMaskFormat
import br.com.blifood.core.log.Loggable.MaskProperty
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.time.OffsetDateTime
import java.time.ZoneOffset

private data class NestedItem(
    val id: Long,
    @MaskProperty
    val secret: String
) : Loggable

private data class SampleLoggable(
    val id: Long,
    @MaskProperty
    val defaultMask: String?,
    @MaskProperty(LogMaskFormat.CPF)
    val cpf: String?,
    @MaskProperty(LogMaskFormat.ADDRESS)
    val address: String?,
    @MaskProperty(LogMaskFormat.EMAIL)
    val email: String?,
    @MaskProperty(LogMaskFormat.NAME)
    val name: String?,
    val description: String?,
    val createdAt: OffsetDateTime,
    val nested: NestedItem?,
    val items: List<NestedItem>
) : Loggable {
    private val hiddenField: String = "should-not-be-logged"
}

class LoggableTest : StringSpec({

    val objectMapper = jacksonObjectMapper()

    val createdAt = OffsetDateTime.of(2024, 1, 15, 10, 30, 0, 0, ZoneOffset.UTC)

    "toJsonLog should mask properties properly and serialize nested objects as valid JSON" {
        val sample = SampleLoggable(
            id = 1L,
            defaultMask = "12345678",
            cpf = "12345678901",
            address = "Rua Floriano Peixoto",
            email = "beleli@gmail.com",
            name = "Carlos Beleli",
            description = "Quoted \"text\" with {braces}",
            createdAt = createdAt,
            nested = NestedItem(10L, "abc"),
            items = listOf(NestedItem(20L, "abcdefg"))
        )

        val json = sample.toJsonLog()
        val parsed: Map<String, Any?> = objectMapper.readValue(json)

        parsed["id"] shouldBe 1
        parsed["defaultMask"] shouldBe "*****"
        parsed["cpf"] shouldBe "123*****01"
        parsed["address"] shouldBe "Rua F*****"
        parsed["email"] shouldBe "b****i@g***l.com"
        parsed["name"] shouldBe "Ca**** Be****"
        parsed["description"] shouldBe "Quoted \"text\" with {braces}"
        parsed["createdAt"] shouldBe "2024-01-15T10:30Z"
        parsed["hiddenField"] shouldBe null

        @Suppress("UNCHECKED_CAST")
        val nested = parsed["nested"] as Map<String, Any?>
        nested["id"] shouldBe 10
        nested["secret"] shouldBe "***"

        @Suppress("UNCHECKED_CAST")
        val items = parsed["items"] as List<Map<String, Any?>>
        items.size shouldBe 1
        items[0]["id"] shouldBe 20
        items[0]["secret"] shouldBe "*****"
    }

    "toJsonLog should preserve null values on masked properties" {
        val sample = SampleLoggable(
            id = 2L,
            defaultMask = null,
            cpf = null,
            address = null,
            email = null,
            name = null,
            description = null,
            createdAt = createdAt,
            nested = null,
            items = emptyList()
        )

        val parsed: Map<String, Any?> = objectMapper.readValue(sample.toJsonLog())

        parsed["defaultMask"] shouldBe null
        parsed["cpf"] shouldBe null
        parsed["address"] shouldBe null
        parsed["email"] shouldBe null
        parsed["name"] shouldBe null
        parsed["nested"] shouldBe null
        parsed["items"] shouldBe emptyList<Any>()
    }

    "toLog should format class name, masked properties and nested Loggable" {
        val item = NestedItem(id = 5L, secret = "topsecret")

        val result = item.toLog()

        result shouldContain "NestedItem("
        result shouldContain "id=5"
        result shouldContain "secret=*****"
    }
})
