package com.ournight.api_server.domain.store.domain

import com.ournight.api_server.domain.user.model.User
import com.ournight.api_server.domain.venue.model.Venue
import jakarta.persistence.*
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import java.util.UUID

enum class StoreType(val value: String) {
	FESTIVAL("축제주점"),
	RENTAL("일일호프")
}

@Converter(autoApply = true)
class StoreCategoryConverter : AttributeConverter<StoreType, String> {
	override fun convertToDatabaseColumn(attribute: StoreType?): String? {
		return attribute?.value
	}

	override fun convertToEntityAttribute(dbData: String?): StoreType? {
		return dbData?.let {
			StoreType.values().find { category -> category.value == it }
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

	@Convert(converter = StoreCategoryConverter::class)
	@Column(name = "type", nullable = false, length = 20)
	var type: StoreType,

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id", nullable = false, columnDefinition = "UUID")
	var host: User,

	@ManyToOne(fetch = FetchType.LAZY, cascade = [CascadeType.MERGE])
	@JoinColumn(name = "venue_id", nullable = false)
	var venue: Venue,

	@Column(name = "bank_name", nullable = false, length = 50)
	var bankName: String = "",

	@Column(name = "account_number", nullable = false, length = 50, unique = true)
	var accountNumber: String = "",

	@Column(name = "is_active", nullable = false)
	var isActive: Boolean = true,

	@Column("time_limit", nullable = false)
	var timeLimit: Int = 120,

	@Column(name = "created_at", nullable = false, updatable = false)
	@CreationTimestamp
	val createdAt: LocalDateTime = LocalDateTime.now(),

	@Column(name = "updated_at", nullable = false)
	@UpdateTimestamp
	var updatedAt: LocalDateTime = LocalDateTime.now()
)

