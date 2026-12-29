package vn.sgunotice;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.sgunotice.service.ScanProgress;

class ScanProgressTest {
  @Test
  void knownPostAloneDoesNotStopAndNewPostAfterBoundaryInvalidatesIt() {
    ScanProgress p = ScanProgress.empty();
    Instant t = Instant.parse("2026-12-29T00:00:00Z");
    p = p.accept(true, t);
    assertThat(p.canStop()).isFalse();
    for (int i = 1; i < 5; i++) p = p.accept(true, t.minusSeconds(i));
    assertThat(p.canStop()).isTrue();
    p = p.accept(false, t.minusSeconds(6));
    assertThat(p.canStop()).isFalse();
    assertThat(p.uncertain()).isTrue();
    for (int i = 7; i < 21; i++) p = p.accept(true, t.minusSeconds(i));
    assertThat(p.canStop()).isTrue();
  }

  @Test
  void missingOrReversedDatesNeedTwoFullKnownGroups() {
    var p = ScanProgress.empty().accept(true, null);
    for (int i = 1; i < 5; i++) p = p.accept(true, null);
    assertThat(p.canStop()).isFalse();
    for (int i = 5; i < 10; i++) p = p.accept(true, null);
    assertThat(p.canStop()).isTrue();
    p = p.accept(true, null).accept(true, null);
    assertThat(p.canStop()).isTrue();
    assertThat(p.accept(false, null).canStop()).isFalse();
    p = ScanProgress.empty().accept(true, Instant.EPOCH).accept(true, Instant.EPOCH.plusSeconds(1));
    assertThat(p.uncertain()).isTrue();
  }
}
