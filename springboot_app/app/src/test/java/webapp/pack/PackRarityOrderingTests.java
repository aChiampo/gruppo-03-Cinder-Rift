package webapp.pack;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PackRarityOrderingTests {
    @Test
    void placesCustomRaritiesAfterTheFourHistoricRarities() {
        assertThat(PackConfigurationValidationService.rank("COMMON")).isZero();
        assertThat(PackConfigurationValidationService.rank("RARE")).isEqualTo(1);
        assertThat(PackConfigurationValidationService.rank("EPIC")).isEqualTo(2);
        assertThat(PackConfigurationValidationService.rank("LEGENDARY")).isEqualTo(3);
        assertThat(PackConfigurationValidationService.rank("CUSTOM")).isEqualTo(4);
    }
}
