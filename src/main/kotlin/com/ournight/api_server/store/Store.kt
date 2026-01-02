package com.ournight.api_server.store

import jakarta.persistence.*

@Entity
@Table(name = "stores")
class Store(
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	val id: Long? = null,

	@Column(nullable = false, length = 100)
	var name: String,

	@Column(length = 500)
	var description: String? = null,

	@Column(length = 50)
	var category: String? = null,

	@Column(name = "university_id")
	var universityId: Long? = null,

	@Column(length = 100)
	var affiliation: String? = null,

	@Column(name = "bank_name", length = 50)
	var bankName: String? = null,

	@Column(name = "account_number", length = 50)
	var accountNumber: String? = null,

	@Column(name = "is_active", nullable = false)
	var isActive: Boolean = true,

	@Column(name = "latitude", columnDefinition = "DECIMAL(10,8)")
	var latitude: Double? = null,

	@Column(name = "longitude", columnDefinition = "DECIMAL(11,8)")
	var longitude: Double? = null
)

