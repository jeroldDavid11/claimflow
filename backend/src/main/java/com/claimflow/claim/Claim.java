package com.claimflow.claim;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

/// An insurance claim (the main record, like a notification in Deceased Estates).
///
/// A JPA entity, so a class with getters and setters rather than a record or `@Data`: Lombok's generated
/// `equals`/`hashCode` on mutable, ID-generated entities breaks sets and Hibernate proxies.
///
/// Most fields may be empty while the claim is a draft; [ClaimValidator] checks them when it is submitted.
@Entity
@Table(name = "claim")
@Getter
@Setter
@NoArgsConstructor
public class Claim {

    /// Database ID.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /// Reference number shown to users, e.g. `CF-000001`. Set from the ID on the first save.
    @Column(unique = true, length = 20)
    private String refNo;

    /// Current stage of the claim.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ClaimStatus status;

    /// Kind of insurance claimed on.
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ClaimType claimType;

    /// The policy the claim is made on.
    @Column(length = 30)
    private String policyNumber;

    /// The policy holder making the claim.
    @Column(length = 100)
    private String claimantName;

    /// The claimant's email address (never emailed by the demo).
    @Column(length = 200)
    private String claimantEmail;

    /// The claimant's phone number.
    @Column(length = 30)
    private String claimantPhone;

    /// The date the loss or damage happened.
    private LocalDate incidentDate;

    /// What happened.
    @Column(length = 2000)
    private String description;

    /// The amount claimed, in dollars.
    @Column(precision = 12, scale = 2)
    private BigDecimal amountClaimed;

    /// The police report number (needed for Motor and Contents claims).
    @Column(length = 30)
    private String policeReportNumber;

    /// Witnesses, other drivers and other people involved, in the order the agent entered them.
    @ElementCollection
    @CollectionTable(name = "claim_third_party", joinColumns = @JoinColumn(name = "claim_id"))
    @OrderColumn(name = "position")
    private List<ThirdParty> thirdParties = new ArrayList<>();

    /// The required documents that have at least one uploaded file (kept in step with the uploads).
    @ElementCollection
    @CollectionTable(name = "claim_document", joinColumns = @JoinColumn(name = "claim_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "document", length = 30)
    private Set<RequiredDocument> documentsProvided = new HashSet<>();

    /// The agent declares the information is true and complete.
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean declarationAccurate;

    /// The agent declares the claimant agreed to the claim being lodged.
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean declarationConsent;

    /// Sign-in name of the agent who lodged the claim (the owner).
    @Column(nullable = false, length = 50)
    private String createdBy;

    /// When the claim was created.
    @Column(nullable = false)
    private Instant createdOn;

    /// When the claim was last changed.
    @Column(nullable = false)
    private Instant modifiedOn;

    /// When the claim was last submitted, or `null` while it has never been submitted.
    private Instant submittedOn;
}
