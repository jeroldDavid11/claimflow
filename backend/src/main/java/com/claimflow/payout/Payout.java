package com.claimflow.payout;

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
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

/// A request to pay money out on a completed claim (like a payment request in Deceased Estates).
///
/// A JPA entity, so getters and setters rather than `@Data` (see `Claim`). Most fields may be empty while it is a
/// draft; [PayoutValidator] checks them when it is submitted.
@Entity
@Table(name = "payout")
@Getter
@Setter
@NoArgsConstructor
public class Payout {

    /// Database ID.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /// Reference number shown to users, e.g. `PO-000001`. Set from the ID on the first save.
    @Column(unique = true, length = 20)
    private String refNo;

    /// The claim paid out on.
    @Column(nullable = false)
    private Long claimId;

    /// Current stage of the payout.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PayoutStatus status;

    /// What the payout pays for.
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private PayoutType payoutType;

    /// Who is paid (a business or the claimant).
    @Column(length = 100)
    private String payeeName;

    /// The invoice, quote or settlement reference being paid.
    @Column(length = 30)
    private String reference;

    /// The amount to pay, in dollars.
    @Column(precision = 12, scale = 2)
    private BigDecimal amount;

    /// The date the payment is due.
    private LocalDate dueDate;

    /// The payee's BSB, as `123-456`.
    @Column(length = 7)
    private String bsb;

    /// The payee's account number.
    @Column(length = 10)
    private String accountNumber;

    /// The agent declares the payee and bank details were checked against the documents.
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean declarationPayeeChecked;

    /// The documents that have at least one uploaded file, each with the claims team's decision (kept in step
    /// with the uploads).
    @ElementCollection
    @CollectionTable(name = "payout_document", joinColumns = @JoinColumn(name = "payout_id"))
    @OrderColumn(name = "position")
    private List<PayoutDocument> documents = new ArrayList<>();

    /// How many times the claims team sent it back for rework.
    @ColumnDefault("0")
    @Column(nullable = false)
    private int reworkCount;

    /// Sign-in name of the agent who requested it (always the claim's owner).
    @Column(nullable = false, length = 50)
    private String createdBy;

    /// When it was created.
    @Column(nullable = false)
    private Instant createdOn;

    /// When it was last changed.
    @Column(nullable = false)
    private Instant modifiedOn;

    /// When it was last submitted, or `null` while never submitted.
    private Instant submittedOn;
}
