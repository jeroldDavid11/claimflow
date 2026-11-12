package com.claimflow.report;

import com.claimflow.claim.FormOptions.Option;
import java.util.List;

/// A report as the Reports screen lists it, with the choices its filters offer.
///
/// @param code        the address name, e.g. `claims`
/// @param label       the title
/// @param description what it shows
/// @param statuses    the statuses it can be filtered by (empty: no status filter)
/// @param types       the types it can be filtered by (empty: no type filter)
public record ReportDefinition(String code, String label, String description, List<Option> statuses,
        List<Option> types) {
}
