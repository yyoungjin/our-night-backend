package com.ournight.api_server.domain.store.domain

import com.fasterxml.jackson.annotation.JsonCreator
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
	RENTAL("일일호프");

	companion object {
		@JvmStatic
		@JsonCreator // JSON의 문자열 값을 Enum으로 변환할 때 사용
		fun from(value: String): StoreType {
			return values().find { it.value == value || it.name == value }
				?: throw IllegalArgumentException("Invalid StoreType: $value")
		}
	}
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
	@JoinColumn(name = "venue_id", nullable = true)
	var venue: Venue? = null,

	@Column(name = "bank_name", length = 50)
	var bankName: String = "",

	@Column(name = "account_number", length = 50)
	var accountNumber: String = "",

	@Column(name = "is_active", nullable = false)
	var isActive: Boolean = true,

	@Column("time_limit", nullable = false)
	var timeLimit: Int = 120,


	@Column(name = "open_time", nullable = false)
	var openTime: LocalDateTime,

	@Column(name = "close_time", nullable = false)
	var closeTime: LocalDateTime,


	@Column(name="group_id", columnDefinition="UUID")  // 대학 주점의 경우, 여러 시간대가 있는 경우 Normalization 없이 하기. 정규화 비용이 더큼
	var groupId: UUID? = null,

	// todo 여러 사진일 때를 위해 수정
	@ElementCollection
	@CollectionTable(name = "store_images", joinColumns = [JoinColumn(name = "store_id")])
	@Column(name = "image_url", length = 500)
	var mainImageUrls: MutableList<String> = mutableListOf(),

	@ElementCollection
	@CollectionTable(name = "store_notices", joinColumns = [JoinColumn(name= "store_id")])
	@Column(name= "content")
	var notices: MutableList<String> = mutableListOf(),

)

