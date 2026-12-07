package com.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.backend.mapper.BloodlineMasterMapper;
import com.backend.mapper.IndividualBloodlineMapper;
import com.backend.mapper.IndividualMapper;
import com.backend.mapper.IndividualMorphMapper;
import com.backend.mapper.MorphMasterMapper;
import com.backend.mapper.PairingMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IndividualServiceSearchTest {

    @Mock
    private IndividualMapper individualMapper;
    @Mock
    private PairingMapper pairingMapper;
    @Mock
    private MorphMasterMapper morphMasterMapper;
    @Mock
    private BloodlineMasterMapper bloodlineMasterMapper;
    @Mock
    private IndividualMorphMapper individualMorphMapper;
    @Mock
    private IndividualBloodlineMapper individualBloodlineMapper;
    @Mock
    private IndividualImageService individualImageService;

    @InjectMocks
    private IndividualService individualService;

    @BeforeEach
    void setUp() {
        when(individualMapper.search(any(), any(), any(), any(), any(), any(), any())).thenReturn(List.of());
    }

    @Test
    void codesArePassedToMapperWithoutDuplicatesOrBlanks() {
        individualService.searchIndividuals(
            "0001", 2026, null,
            Arrays.asList("1", " 0 ", "1", " "),
            Arrays.asList("2", "1", "2"),
            Arrays.asList("1", "1"),
            null
        );

        verify(individualMapper).search(
            eq("0001"), eq(2026), isNull(),
            eq(List.of("1", "0")), eq(List.of("2", "1")), eq(List.of("1")), isNull());
    }

    @Test
    void filtersAreNotAppliedWhenNotSpecified() {
        individualService.searchIndividuals("0001", 2026, null, null, null, null, null);
        individualService.searchIndividuals("0001", 2026, null, List.of(""), List.of(" "), List.of(""), List.of(""));

        verify(individualMapper, times(2))
            .search(eq("0001"), eq(2026), isNull(), isNull(), isNull(), isNull(), isNull());
    }

    @Test
    void singleLifeStatusIsPassedAndBothStatusesMeanNoFilter() {
        individualService.searchIndividuals("0001", 2026, null, null, null, null, List.of("alive"));
        verify(individualMapper).search(any(), any(), any(), any(), any(), any(), eq("alive"));

        individualService.searchIndividuals("0001", 2026, null, null, null, null, List.of("dead"));
        verify(individualMapper).search(any(), any(), any(), any(), any(), any(), eq("dead"));

        individualService.searchIndividuals("0001", 2026, null, null, null, null, List.of("alive", "dead"));
        verify(individualMapper).search(any(), any(), any(), any(), any(), any(), isNull());
    }

    @Test
    void invalidValuesAreRejectedWithBadRequest() {
        assertBadRequest(() -> individualService.searchIndividuals("0001", 2026, null, List.of("0", "9"), null, null, null));
        assertBadRequest(() -> individualService.searchIndividuals("0001", 2026, null, null, List.of("M"), null, null));
        assertBadRequest(() -> individualService.searchIndividuals("0001", 2026, null, null, null, List.of("2"), null));
        assertBadRequest(() -> individualService.searchIndividuals("0001", 2026, null, null, null, null, List.of("sold")));

        verify(individualMapper, never()).search(any(), any(), any(), any(), any(), any(), any());
    }

    private void assertBadRequest(Runnable call) {
        assertThatThrownBy(call::run)
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
