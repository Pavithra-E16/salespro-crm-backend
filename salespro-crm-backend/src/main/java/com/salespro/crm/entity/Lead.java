package com.salespro.crm.entity;

import com.salespro.crm.enums.LeadStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * A potential customer. Maps to the existing `leads` table.
 */
@Entity
@Table(name = "leads")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Lead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", length = 100)
    private String lastName;

    @Column(name = "email", length = 150)
    private String email;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "company", length = 150)
    private String company;

    /** Free text, e.g. "Website", "Referral", "Trade show". */
    @Column(name = "source", length = 100)
    private String source;

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private LeadStatus status;

    /** The sales employee responsible for this lead. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to")
    private User assignedTo;

    /**
     * The customer this lead became, if it was converted.
     *
     * This is the inverse (read-only) side of
     * customers.converted_from_lead_id. Mapping it this way gives us
     * lead.getConvertedCustomer() without adding a second column to the
     * leads table, which would have created a leads -> customers -> leads
     * foreign key cycle.
     *
     * The UNIQUE index on customers.converted_from_lead_id is what makes
     * this a one-to-one and enforces "a lead may be converted only once"
     * at the database level.
     */
    @OneToOne(mappedBy = "convertedFromLead", fetch = FetchType.LAZY)
    private Customer convertedCustomer;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** True once this lead has become a customer. */
    public boolean isConverted() {
        return status == LeadStatus.CONVERTED || convertedCustomer != null;
    }
}
