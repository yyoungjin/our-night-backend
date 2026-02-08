package com.ournight.api_server.domain.venue.model


import jakarta.persistence.*
import java.util.UUID

@Entity
@Table(name = "venue_menu_category")
class VenueMenuCategory(
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", columnDefinition = "UUID")
    val id: UUID? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id", nullable = false, columnDefinition = "UUID")
    val venue: Venue,

    @Column(name = "name", nullable = false, length = 100)
    val name: String,

    @Column(name = "sequence", nullable = false)
    val sequence: Int = 0,
)