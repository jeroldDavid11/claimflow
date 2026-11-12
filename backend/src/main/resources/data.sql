-- ClaimFlow sample data: loaded into the H2 database at every start-up (made-up people and policies).
-- Agents: agent1 (Sam Lee), agent2 (Priya Shah). Every status appears at least once.
INSERT INTO claim (ref_no, status, claim_type, policy_number, claimant_name, claimant_email, incident_date, description, amount_claimed, created_by, created_on, modified_on) VALUES
('CF-000001', 'COMPLETED',     'MOTOR',    'MTR-104552', 'Olivia Turner',   'olivia.turner@example.com',  '2026-08-14', 'Rear-ended at traffic lights on Ann Street. Bumper and boot lid damaged.',            4850.00, 'agent1', '2026-08-15T09:12:00Z', '2026-09-02T14:30:00Z'),
('CF-000002', 'COMPLETED',     'HOME',     'HOM-220871', 'Liam Nguyen',     'liam.nguyen@example.com',    '2026-08-21', 'Storm damage: tree branch through the roof, water in the main bedroom.',            18400.00, 'agent2', '2026-08-22T01:40:00Z', '2026-09-20T03:05:00Z'),
('CF-000003', 'UNDER_REVIEW',  'CONTENTS', 'CNT-330194', 'Charlotte Wilson','charlotte.w@example.com',    '2026-10-03', 'Break-in. Laptop, television and jewellery taken. Police report attached.',         7325.50, 'agent1', '2026-10-04T08:20:00Z', '2026-10-06T22:15:00Z'),
('CF-000004', 'UNDER_REVIEW',  'TRAVEL',   'TRV-450063', 'Noah Patel',      'noah.patel@example.com',     '2026-09-28', 'Flight to Bali cancelled due to volcanic ash; hotel non-refundable.',               2140.00, 'agent2', '2026-10-01T05:55:00Z', '2026-10-02T00:10:00Z'),
('CF-000005', 'UNDER_REVIEW',  'MOTOR',    'MTR-108843', 'Ava Robinson',    'ava.robinson@example.com',   '2026-10-19', 'Hail damage to bonnet, roof and windscreen during the Brisbane storm.',             6210.00, 'agent1', '2026-10-20T23:45:00Z', '2026-10-21T02:30:00Z'),
('CF-000006', 'REWORK',        'HOME',     'HOM-224410', 'William Harris',  'w.harris@example.com',       '2026-09-11', 'Burst pipe under the kitchen sink. Cabinets and flooring replaced.',                9875.00, 'agent1', '2026-09-12T04:00:00Z', '2026-10-08T06:45:00Z'),
('CF-000007', 'REWORK',        'HEALTH',   'HLT-510337', 'Isla Martin',     'isla.martin@example.com',    '2026-09-30', 'Knee arthroscopy, private hospital. Itemised invoice still to come.',               3560.00, 'agent2', '2026-10-02T07:25:00Z', '2026-10-10T01:00:00Z'),
('CF-000008', 'DRAFT',         'CONTENTS', 'CNT-331520', 'Jack Thompson',   'jack.t@example.com',         '2026-11-02', 'Mobile phone dropped in the river while kayaking.',                                 1299.00, 'agent1', '2026-11-03T03:10:00Z', '2026-11-03T03:10:00Z'),
('CF-000009', 'DRAFT',         'MOTOR',    'MTR-109921', 'Mia White',       'mia.white@example.com',      '2026-11-06', 'Side mirror broken in a car park. Other driver left no details.',                    480.00, 'agent2', '2026-11-07T00:35:00Z', '2026-11-07T00:35:00Z'),
('CF-000010', 'CANCELLED',     'TRAVEL',   'TRV-452288', 'Henry Clarke',    'henry.clarke@example.com',   '2026-08-02', 'Lost luggage in Singapore - bag later found and returned by the airline.',            950.00, 'agent1', '2026-08-03T10:00:00Z', '2026-08-12T05:20:00Z'),
('CF-000011', 'DRAFT_DELETED', 'HOME',     'HOM-225006', 'Grace Lewis',     'grace.lewis@example.com',    '2026-10-25', 'Duplicate of another claim - deleted by the agent.',                                  0.00, 'agent1', '2026-10-26T02:00:00Z', '2026-10-26T02:15:00Z'),
('CF-000012', 'COMPLETED',     'HEALTH',   'HLT-512904', 'Lucas Walker',    'lucas.walker@example.com',   '2026-07-17', 'Emergency appendectomy. Hospital and specialist fees.',                             12780.00, 'agent2', '2026-07-20T06:30:00Z', '2026-08-05T04:40:00Z'),
('CF-000013', 'UNDER_REVIEW',  'HOME',     'HOM-226739', 'Zoe Hall',        'zoe.hall@example.com',       '2026-11-01', 'Fence and garden shed destroyed by a neighbour''s falling tree.',                   5400.00, 'agent2', '2026-11-02T22:00:00Z', '2026-11-04T01:30:00Z'),
('CF-000014', 'COMPLETED',     'CONTENTS', 'CNT-334087', 'Ethan Young',     'ethan.young@example.com',    '2026-06-09', 'Bicycle stolen from a locked garage.',                                               2350.00, 'agent1', '2026-06-10T08:00:00Z', '2026-06-25T03:00:00Z'),
('CF-000015', 'CANCELLED',     'MOTOR',    'MTR-111530', 'Ruby King',       'ruby.king@example.com',      '2026-09-04', 'Windscreen chip - repaired under warranty, claim withdrawn.',                         320.00, 'agent2', '2026-09-05T01:15:00Z', '2026-09-06T00:20:00Z'),
('CF-000016', 'REWORK',        'TRAVEL',   'TRV-455714', 'Leo Scott',       'leo.scott@example.com',      '2026-10-12', 'Medical treatment in Japan after a skiing fall. Receipts in Japanese, need translation.', 4120.00, 'agent1', '2026-10-15T09:40:00Z', '2026-10-22T05:10:00Z');

-- Part 2 extras: phone numbers, police reports, submit dates and declarations for the submitted claims.
UPDATE claim SET claimant_phone = '0400 000 ' || LPAD(CAST(id AS VARCHAR), 3, '0');
UPDATE claim SET police_report_number = 'QP' || SUBSTRING(policy_number, 5)
    WHERE claim_type IN ('MOTOR', 'CONTENTS') AND status NOT IN ('DRAFT', 'DRAFT_DELETED');
UPDATE claim SET submitted_on = DATEADD('HOUR', 2, created_on), declaration_accurate = TRUE, declaration_consent = TRUE
    WHERE status NOT IN ('DRAFT', 'DRAFT_DELETED');

-- Documents ticked: everything the claim type needs on reviewed claims; only the claim form on rework claims.
INSERT INTO claim_document (claim_id, document)
SELECT c.id, d.document FROM claim c
JOIN (VALUES
    ('MOTOR', 'CLAIM_FORM'), ('MOTOR', 'POLICE_REPORT'), ('MOTOR', 'PHOTOS'), ('MOTOR', 'REPAIR_QUOTE'),
    ('HOME', 'CLAIM_FORM'), ('HOME', 'PHOTOS'), ('HOME', 'REPAIR_QUOTE'),
    ('CONTENTS', 'CLAIM_FORM'), ('CONTENTS', 'POLICE_REPORT'), ('CONTENTS', 'PHOTOS'), ('CONTENTS', 'PROOF_OF_OWNERSHIP'),
    ('TRAVEL', 'CLAIM_FORM'), ('TRAVEL', 'PROOF_OF_OWNERSHIP'), ('TRAVEL', 'TRAVEL_BOOKING'), ('TRAVEL', 'MEDICAL_INVOICE'),
    ('HEALTH', 'CLAIM_FORM'), ('HEALTH', 'MEDICAL_INVOICE')
) AS d(claim_type, document) ON d.claim_type = c.claim_type
WHERE c.status IN ('UNDER_REVIEW', 'COMPLETED', 'CANCELLED');
INSERT INTO claim_document (claim_id, document)
SELECT id, 'CLAIM_FORM' FROM claim WHERE status = 'REWORK';

-- Third parties.
INSERT INTO claim_third_party (claim_id, position, name, role, phone, details) VALUES
((SELECT id FROM claim WHERE ref_no = 'CF-000001'), 0, 'Daniel Brooks', 'OTHER_DRIVER', '0411 222 333', 'White Hilux, rego 123ABC. Admitted fault.'),
((SELECT id FROM claim WHERE ref_no = 'CF-000001'), 1, 'Hannah Price',  'WITNESS',      '0422 333 444', 'Pedestrian at the crossing.'),
((SELECT id FROM claim WHERE ref_no = 'CF-000013'), 0, 'Peter Long',    'OTHER_PARTY',  '0433 444 555', 'Neighbour; owns the tree.'),
((SELECT id FROM claim WHERE ref_no = 'CF-000009'), 0, NULL,            'OTHER_DRIVER', NULL,           'Left no details.');

-- History: created and submitted for every claim, then each decision with its comment.
INSERT INTO action_history (claim_id, action, actioned_by, actioned_on)
SELECT id, 'CREATED', created_by, created_on FROM claim;
INSERT INTO action_history (claim_id, action, actioned_by, actioned_on)
SELECT id, 'SUBMITTED', created_by, submitted_on FROM claim WHERE submitted_on IS NOT NULL;
INSERT INTO action_history (claim_id, action, comments, actioned_by, actioned_on)
SELECT id, d.action, d.comments, d.actioned_by, modified_on FROM claim
JOIN (VALUES
    ('CF-000001', 'ACCEPTED',      'Repair quote approved. Other driver admitted fault.', 'claims1'),
    ('CF-000002', 'ACCEPTED',      'Builder''s quote checked against the storm report.',   'claims1'),
    ('CF-000006', 'REWORK',        'Please add the plumber''s invoice and photos of the damage.', 'claims1'),
    ('CF-000007', 'REWORK',        'The itemised hospital invoice is needed.',            'claims1'),
    ('CF-000010', 'CANCELLED',     'The airline returned the bag, so there is nothing to pay.', 'claims1'),
    ('CF-000011', 'DRAFT_DELETED', NULL,                                                  'agent1'),
    ('CF-000012', 'ACCEPTED',      NULL,                                                  'claims1'),
    ('CF-000014', 'ACCEPTED',      'Receipt for the bicycle supplied.',                   'claims1'),
    ('CF-000015', 'CANCELLED',     'Withdrawn by the claimant: repaired under warranty.', 'claims1'),
    ('CF-000016', 'REWORK',        'The receipts need an English translation.',           'claims1')
) AS d(ref_no, action, comments, actioned_by) ON d.ref_no = claim.ref_no;

-- Part 3: payouts on the completed claims (CF-000001, CF-000002, CF-000012, CF-000014). Every status appears.
INSERT INTO payout (ref_no, claim_id, status, payout_type, payee_name, reference, amount, due_date, bsb, account_number, declaration_payee_checked, rework_count, created_by, created_on, modified_on, submitted_on) VALUES
('PO-000001', (SELECT id FROM claim WHERE ref_no = 'CF-000001'), 'ACCEPTED',     'REPAIRER',           'Brisbane Smash Repairs',  'INV-20931', 4200.00,  '2026-09-20', '064-000', '12345678', TRUE,  0, 'agent1', '2026-09-03T01:00:00Z', '2026-09-08T04:30:00Z', '2026-09-03T02:00:00Z'),
('PO-000002', (SELECT id FROM claim WHERE ref_no = 'CF-000001'), 'UNDER_REVIEW', 'REIMBURSE_CLAIMANT', 'Olivia Turner',           'TOW-5512',  450.00,   '2026-11-30', '084-004', '55501234', TRUE,  0, 'agent1', '2026-11-05T00:30:00Z', '2026-11-09T23:10:00Z', '2026-11-05T01:00:00Z'),
('PO-000003', (SELECT id FROM claim WHERE ref_no = 'CF-000002'), 'REWORK',       'REPAIRER',           'Coastal Roofing Pty Ltd', 'Q-7781',    18400.00, '2026-12-15', '034-002', '98765432', TRUE,  1, 'agent2', '2026-09-21T02:00:00Z', '2026-09-24T05:00:00Z', '2026-09-21T03:00:00Z'),
('PO-000004', (SELECT id FROM claim WHERE ref_no = 'CF-000012'), 'UNDER_REVIEW', 'SETTLEMENT',         'Lucas Walker',            'SET-0012',  12780.00, '2026-11-25', '062-123', '10293847', TRUE,  0, 'agent2', '2026-11-06T03:00:00Z', '2026-11-06T04:00:00Z', '2026-11-06T04:00:00Z'),
('PO-000005', (SELECT id FROM claim WHERE ref_no = 'CF-000014'), 'DRAFT',        'SETTLEMENT',         'Ethan Young',             NULL,        2350.00,  NULL,         NULL,      NULL,       FALSE, 0, 'agent1', '2026-11-10T22:00:00Z', '2026-11-10T22:00:00Z', NULL),
('PO-000006', (SELECT id FROM claim WHERE ref_no = 'CF-000012'), 'CANCELLED',    'REIMBURSE_CLAIMANT', 'Lucas Walker',            'RCPT-88',   500.00,   '2026-08-20', '062-123', '10293847', TRUE,  0, 'agent2', '2026-08-06T01:00:00Z', '2026-08-07T02:00:00Z', '2026-08-06T02:00:00Z');

-- Documents, with the claims team's decision on each.
INSERT INTO payout_document (payout_id, position, document_type, decision, decided_by, decided_on) VALUES
((SELECT id FROM payout WHERE ref_no = 'PO-000001'), 0, 'INVOICE',           'ACCEPTED',     'claims1', '2026-09-08T04:00:00Z'),
((SELECT id FROM payout WHERE ref_no = 'PO-000001'), 1, 'BANK_DETAILS',      'ACCEPTED',     'claims1', '2026-09-08T04:10:00Z'),
((SELECT id FROM payout WHERE ref_no = 'PO-000002'), 0, 'INVOICE',           'ACCEPTED',     'claims1', '2026-11-09T23:10:00Z'),
((SELECT id FROM payout WHERE ref_no = 'PO-000002'), 1, 'PROOF_OF_PAYMENT',  NULL,           NULL,      NULL),
((SELECT id FROM payout WHERE ref_no = 'PO-000002'), 2, 'BANK_DETAILS',      NULL,           NULL,      NULL),
((SELECT id FROM payout WHERE ref_no = 'PO-000003'), 0, 'INVOICE',           'ACCEPTED',     'claims1', '2026-09-24T04:50:00Z'),
((SELECT id FROM payout WHERE ref_no = 'PO-000003'), 1, 'BANK_DETAILS',      'NOT_ACCEPTED', 'claims1', '2026-09-24T04:55:00Z'),
((SELECT id FROM payout WHERE ref_no = 'PO-000004'), 0, 'SETTLEMENT_LETTER', NULL,           NULL,      NULL),
((SELECT id FROM payout WHERE ref_no = 'PO-000004'), 1, 'BANK_DETAILS',      NULL,           NULL,      NULL),
((SELECT id FROM payout WHERE ref_no = 'PO-000006'), 0, 'PROOF_OF_PAYMENT',  NULL,           NULL,      NULL),
((SELECT id FROM payout WHERE ref_no = 'PO-000006'), 1, 'BANK_DETAILS',      NULL,           NULL,      NULL);

-- Payout history: created and submitted, then the document decisions and payout decisions.
INSERT INTO action_history (claim_id, payout_id, action, actioned_by, actioned_on)
SELECT claim_id, id, 'CREATED', created_by, created_on FROM payout;
INSERT INTO action_history (claim_id, payout_id, action, actioned_by, actioned_on)
SELECT claim_id, id, 'SUBMITTED', created_by, submitted_on FROM payout WHERE submitted_on IS NOT NULL;
INSERT INTO action_history (claim_id, payout_id, action, comments, actioned_by, actioned_on)
SELECT p.claim_id, p.id, CASE d.decision WHEN 'ACCEPTED' THEN 'DOCUMENT_ACCEPTED' ELSE 'DOCUMENT_NOT_ACCEPTED' END,
       CASE d.document_type WHEN 'INVOICE' THEN 'Invoice or quote' WHEN 'BANK_DETAILS' THEN 'Payee bank details' END,
       d.decided_by, d.decided_on
FROM payout_document d JOIN payout p ON p.id = d.payout_id WHERE d.decision IS NOT NULL;
INSERT INTO action_history (claim_id, payout_id, action, comments, actioned_by, actioned_on)
SELECT p.claim_id, p.id, d.action, d.comments, 'claims1', p.modified_on FROM payout p
JOIN (VALUES
    ('PO-000001', 'ACCEPTED',  NULL),
    ('PO-000003', 'REWORK',    'The bank details are not on the roofer''s letterhead.'),
    ('PO-000006', 'CANCELLED', 'Duplicate of PO-000004.')
) AS d(ref_no, action, comments) ON d.ref_no = p.ref_no;

-- Part 5: sample files. One small PDF ("ClaimFlow sample document") stands in for every document already provided
-- on the submitted claims and payouts. Drafts have no files; the rework items keep their gaps to fix.
INSERT INTO file_content (content) VALUES (X'255044462D312E340A312030206F626A0A3C3C202F54797065202F436174616C6F67202F5061676573203220302052203E3E0A656E646F626A0A322030206F626A0A3C3C202F54797065202F5061676573202F4B696473205B33203020525D202F436F756E742031203E3E0A656E646F626A0A332030206F626A0A3C3C202F54797065202F50616765202F506172656E74203220302052202F4D65646961426F78205B30203020353935203834325D202F436F6E74656E7473203420302052202F5265736F7572636573203C3C202F466F6E74203C3C202F4631203520302052203E3E203E3E203E3E0A656E646F626A0A342030206F626A0A3C3C202F4C656E677468203536203E3E0A73747265616D0A4254202F4631203138205466203732203732302054642028436C61696D466C6F772073616D706C6520646F63756D656E742920546A2045540A656E6473747265616D0A656E646F626A0A352030206F626A0A3C3C202F54797065202F466F6E74202F53756274797065202F5479706531202F42617365466F6E74202F48656C766574696361203E3E0A656E646F626A0A787265660A3020360A303030303030303030302036353533352066200A30303030303030303039203030303030206E200A30303030303030303538203030303030206E200A30303030303030313135203030303030206E200A30303030303030323431203030303030206E200A30303030303030333437203030303030206E200A747261696C65720A3C3C202F53697A652036202F526F6F74203120302052203E3E0A7374617274787265660A3431370A2525454F460A');

INSERT INTO document_file (claim_id, payout_id, document_type, file_name, content_type, size_bytes, sha256, content_id, active, uploaded_by, uploaded_on)
SELECT c.id, NULL, d.document, LOWER(REPLACE(d.document, '_', '-')) || '-' || c.ref_no || '.pdf', 'application/pdf', 600,
       '61ec0f56fd915341a891219d972e436b95f7a38a71b2a091f2bcfef5a3b0e69a', (SELECT MIN(id) FROM file_content), TRUE, c.created_by, DATEADD('MINUTE', 30, c.created_on)
FROM claim_document d JOIN claim c ON c.id = d.claim_id;

INSERT INTO document_file (claim_id, payout_id, document_type, file_name, content_type, size_bytes, sha256, content_id, active, uploaded_by, uploaded_on)
SELECT p.claim_id, p.id, d.document_type, LOWER(REPLACE(d.document_type, '_', '-')) || '-' || p.ref_no || '.pdf', 'application/pdf', 600,
       '61ec0f56fd915341a891219d972e436b95f7a38a71b2a091f2bcfef5a3b0e69a', (SELECT MIN(id) FROM file_content), TRUE, p.created_by, DATEADD('MINUTE', 30, p.created_on)
FROM payout_document d JOIN payout p ON p.id = d.payout_id;
