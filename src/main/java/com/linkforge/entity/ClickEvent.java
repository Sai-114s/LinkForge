package com.linkforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Persistent entity recording an individual redirect click event for a shortened URL.
 */
@Entity
@Table(
        name = "click_events",
        indexes = {
                @Index(name = "idx_click_events_url_id", columnList = "url_id"),
                @Index(name = "idx_click_events_short_code_clicked_at", columnList = "short_code, clicked_at"),
                @Index(name = "idx_click_events_clicked_at", columnList = "clicked_at")
        }
)
public class ClickEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "url_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_click_events_url")
    )
    private Url url;

    @Column(name = "short_code", nullable = false, length = 32)
    private String shortCode;

    @Column(name = "clicked_at", nullable = false, updatable = false)
    private LocalDateTime clickedAt;

    protected ClickEvent() {
        // Required by JPA
    }

    public ClickEvent(Url url, String shortCode) {
        this.url = url;
        this.shortCode = shortCode;
    }

    @PrePersist
    void onCreate() {
        if (this.shortCode == null && this.url != null) {
            this.shortCode = this.url.getShortCode();
        }
        if (this.clickedAt == null) {
            this.clickedAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Url getUrl() {
        return url;
    }

    public void setUrl(Url url) {
        this.url = url;
    }

    public String getShortCode() {
        return shortCode;
    }

    public void setShortCode(String shortCode) {
        this.shortCode = shortCode;
    }

    public LocalDateTime getClickedAt() {
        return clickedAt;
    }

    public void setClickedAt(LocalDateTime clickedAt) {
        this.clickedAt = clickedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ClickEvent other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
