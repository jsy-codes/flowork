package com.flowork.flowork.domain.contribution.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvFieldTest {

    @Test
    @DisplayName("수식으로 실행될 수 있는 값(=, +, -, @, 탭, CR로 시작)은 앞에 '를 붙인다")
    void neutralizesFormulas() {
        assertThat(ContributionService.csvField("=HYPERLINK(\"http://x\")"))
                .isEqualTo("\"'=HYPERLINK(\"\"http://x\"\")\"");
        assertThat(ContributionService.csvField("+1")).isEqualTo("'+1");
        assertThat(ContributionService.csvField("-1")).isEqualTo("'-1");
        assertThat(ContributionService.csvField("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(ContributionService.csvField("\tcmd")).isEqualTo("'\tcmd");
    }

    @Test
    @DisplayName("쉼표·따옴표·줄바꿈이 있으면 따옴표로 감싸고, 평범한 값은 그대로 둔다")
    void quotesSpecialCharacters() {
        assertThat(ContributionService.csvField("a,b")).isEqualTo("\"a,b\"");
        assertThat(ContributionService.csvField("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(ContributionService.csvField("line\nbreak")).isEqualTo("\"line\nbreak\"");
        assertThat(ContributionService.csvField("alice_01")).isEqualTo("alice_01");
        assertThat(ContributionService.csvField(null)).isEmpty();
    }
}
