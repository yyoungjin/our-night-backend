package com.ournight.api_server.domain.store.domain

import jakarta.persistence.*
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import java.util.UUID

enum class StoreCategory(val value: String) {
	FESTIVAL("F"),
	RESTAURANT("R")
}

@Converter(autoApply = true)
class StoreCategoryConverter : AttributeConverter<StoreCategory, String> {
	override fun convertToDatabaseColumn(attribute: StoreCategory?): String? {
		return attribute?.value
	}

	override fun convertToEntityAttribute(dbData: String?): StoreCategory? {
		return dbData?.let {
			StoreCategory.values().find { category -> category.value == it }
		}
	}
}

@Entity
@Table(name = "stores")
class Store(
	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", columnDefinition = "UUID")
	val id: UUID? = null,

	@Column(nullable = false, length = 100)
	var name: String,

	@Column(nullable = false, length = 500)
	var description: String = "",

	@Column(nullable = false, length = 200)
	var address: String = "",

	@Column(nullable = false, length = 1)
	@Convert(converter = StoreCategoryConverter::class)
	var category: StoreCategory = StoreCategory.FESTIVAL,

	@Column(name = "university_id")
	var universityId: Long? = null,

	@Column(nullable = false, length = 100)
	var affiliation: String = "",

	@Column(name = "bank_name", nullable = false, length = 50)
	var bankName: String = "",

	@Column(name = "account_number", nullable = false, length = 50, unique = true)
	var accountNumber: String = "",

	@Column(name = "is_active", nullable = false)
	var isActive: Boolean = true,

	@Column(name = "latitude", nullable = false, columnDefinition = "DECIMAL(10,8)")
	var latitude: Double = 0.0,

	@Column(name = "longitude", nullable = false, columnDefinition = "DECIMAL(11,8)")
	var longitude: Double = 0.0,

	@Column(name = "created_at", nullable = false, updatable = false)
	@CreationTimestamp
	val createdAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "updated_at", nullable = false)
	@UpdateTimestamp
	var updatedAt: LocalDateTime = LocalDateTime.now()
)

