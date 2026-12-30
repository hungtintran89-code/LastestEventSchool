package vn.sgunotice.service;

import java.time.Instant;

/** Durable scan state; known means K0, never a post just inserted in this cycle. */
public record ScanProgress(
    int count,
    int known,
    int knownGroups,
    int total,
    boolean uncertain,
    boolean boundary,
    Instant previousDate) {
  public static ScanProgress empty() {
    return new ScanProgress(0, 0, 0, 0, false, false, null);
  }

  public ScanProgress accept(boolean wasKnown, Instant date) {
    boolean introduced =
        date == null
            || (previousDate != null && date.isAfter(previousDate))
            || (boundary && !wasKnown)
            || (known > 0 && !wasKnown);
    boolean u = uncertain || introduced;
    // Once two known groups established an uncertain boundary, extra KNOWN rows with missing
    // dates do not revoke it. An unseen ID always revokes it, including a batch extra.
    boolean b = boundary && wasKnown && (uncertain || !introduced);
    int c = count + 1, k = known + (wasKnown ? 1 : 0), groups = knownGroups;
    if (c == 5) {
      groups = k == 5 ? groups + 1 : 0;
      if (!u && k > 0) b = true;
      if (u) b = groups >= 2;
      c = 0;
      k = 0;
    }
    return new ScanProgress(c, k, groups, total + 1, u, b, date);
  }

  public boolean canStop() {
    return boundary;
  }
}
