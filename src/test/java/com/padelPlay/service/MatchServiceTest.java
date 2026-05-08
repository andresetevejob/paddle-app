package com.padelPlay.service;

import com.padelPlay.entity.*;
import com.padelPlay.entity.enums.StatutMatch;
import com.padelPlay.entity.enums.StatutPaiement;
import com.padelPlay.entity.enums.StatutReservation;
import com.padelPlay.entity.enums.TypeMatch;
import com.padelPlay.entity.enums.TypeMembre;
import com.padelPlay.exception.BusinessException;
import com.padelPlay.exception.ResourceNotFoundException;
import com.padelPlay.repository.MatchRepository;
import com.padelPlay.repository.PaiementRepository;
import com.padelPlay.repository.ReservationRepository;
import com.padelPlay.service.impl.MatchServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("MatchService tests")
class MatchServiceTest {

    @Mock
    private MatchRepository matchRepository;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private PaiementRepository paiementRepository;

    @Mock
    private MembreService membreService;

    @Mock
    private TerrainService terrainService;

    @InjectMocks
    private MatchServiceImpl matchService;

    private Site site;
    private Terrain terrain;
    private Membre organisateurGlobal;
    private Membre organisateurSite;
    private Membre organisateurLibre;
    private Match matchPrive;
    private Match matchPublic;

    @BeforeEach
    void setUp() {
        site = Site.builder()
                .nom("Padel Club Lyon")
                .adresse("12 rue de la République")
                .heureOuverture(LocalTime.of(8, 0))
                .heureFermeture(LocalTime.of(22, 0))
                .dureeMatchMinutes(90)
                .dureeEntreMatchMinutes(15)
                .anneeCivile(2025)
                .build();

        site.setJoursFermeture(new ArrayList<>());

        terrain = Terrain.builder()
                .nom("Court A")
                .site(site)
                .build();

        organisateurGlobal = Membre.builder()
                .matricule("G1001")
                .nom("Martin")
                .prenom("Lucas")
                .typeMembre(TypeMembre.GLOBAL)
                .solde(0.0)
                .build();

        organisateurSite = Membre.builder()
                .matricule("S10001")
                .nom("Bernard")
                .prenom("Tom")
                .typeMembre(TypeMembre.SITE)
                .solde(0.0)
                .site(site)
                .build();

        organisateurLibre = Membre.builder()
                .matricule("L10001")
                .nom("Petit")
                .prenom("Alex")
                .typeMembre(TypeMembre.LIBRE)
                .solde(0.0)
                .build();

        Reservation reservationOrganisateur = Reservation.builder()
                .membre(organisateurGlobal)
                .statut(StatutReservation.CONFIRMEE)
                .build();

        matchPrive = Match.builder()
                .terrain(terrain)
                .organisateur(organisateurGlobal)
                .date(LocalDate.now().plusDays(25))
                .heureDebut(LocalTime.of(15, 0))
                .heureFin(LocalTime.of(16, 30))
                .typeMatch(TypeMatch.PRIVE)
                .statut(StatutMatch.PLANIFIE)
                .prixTotal(60.0)
                .prixParJoueur(15.0)
                .reservations(new ArrayList<>(List.of(reservationOrganisateur)))
                .build();
        reservationOrganisateur.setMatch(matchPrive);

        Reservation reservationOrganisateurPublic = Reservation.builder()
                .membre(organisateurGlobal)
                .statut(StatutReservation.CONFIRMEE)
                .build();

        matchPublic = Match.builder()
                .terrain(terrain)
                .organisateur(organisateurGlobal)
                .date(LocalDate.now().plusDays(25))
                .heureDebut(LocalTime.of(17, 0))
                .heureFin(LocalTime.of(18, 30))
                .typeMatch(TypeMatch.PUBLIC)
                .statut(StatutMatch.PLANIFIE)
                .prixTotal(60.0)
                .prixParJoueur(15.0)
                .reservations(new ArrayList<>(List.of(reservationOrganisateurPublic)))
                .build();
        reservationOrganisateurPublic.setMatch(matchPublic);
    }

    // ================================================================
    // CREATE
    // ================================================================
    @Nested
    @DisplayName("create()")
    class CreateTests {

        @Test
        @DisplayName("should create a PRIVE match with automatic reservation for organizer")
        void shouldCreatePriveMatchWithGlobalMember() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);
            when(matchRepository.findByTerrainIdAndDateAndStatutNot(any(), any(), any())).thenReturn(List.of());
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(paiementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(25))
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            Match result = matchService.create(match, 1L, 1L);

            assertThat(result).isNotNull();
            assertThat(result.getTypeMatch()).isEqualTo(TypeMatch.PRIVE);
            assertThat(result.getStatut()).isEqualTo(StatutMatch.PLANIFIE);
            assertThat(result.getPrixTotal()).isEqualTo(60.0);
            assertThat(result.getPrixParJoueur()).isEqualTo(15.0);
            assertThat(result.getHeureFin()).isEqualTo(LocalTime.of(16, 30));

            // Verify reservation was created for organizer
            verify(reservationRepository, times(1)).save(any(Reservation.class));
            verify(paiementRepository, times(1)).save(any(Paiement.class));
        }

        @Test
        @DisplayName("should create a PUBLIC match with automatic reservation for organizer")
        void shouldCreatePublicMatch() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);
            when(matchRepository.findByTerrainIdAndDateAndStatutNot(any(), any(), any())).thenReturn(List.of());
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(paiementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(25))
                    .heureDebut(LocalTime.of(17, 0))
                    .typeMatch(TypeMatch.PUBLIC)
                    .build();

            Match result = matchService.create(match, 1L, 1L);

            assertThat(result.getTypeMatch()).isEqualTo(TypeMatch.PUBLIC);
            verify(reservationRepository, times(1)).save(any(Reservation.class));
        }

        @Test
        @DisplayName("should auto calculate heureFin from site dureeMatchMinutes")
        void shouldAutoCalculateHeureFin() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);
            when(matchRepository.findByTerrainIdAndDateAndStatutNot(any(), any(), any())).thenReturn(List.of());
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(paiementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(25))
                    .heureDebut(LocalTime.of(10, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            Match result = matchService.create(match, 1L, 1L);

            assertThat(result.getHeureFin()).isEqualTo(LocalTime.of(11, 30));
        }

        @Test
        @DisplayName("should throw BusinessException when organizer has outstanding balance")
        void shouldThrowWhenOrganizerHasBalance() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(true);

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(25))
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatThrownBy(() -> matchService.create(match, 1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("outstanding balance");

            verify(matchRepository, never()).save(any());
        }

        @Test
        @DisplayName("should throw BusinessException when organizer has active penalty")
        void shouldThrowWhenOrganizerHasPenalty() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(true);

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(25))
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatThrownBy(() -> matchService.create(match, 1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("active penalty");

            verify(matchRepository, never()).save(any());
        }

        @Test
        @DisplayName("should throw BusinessException when GLOBAL books less than 21 days in advance")
        void shouldThrowWhenGlobalBooksTooLate() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(15))
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatThrownBy(() -> matchService.create(match, 1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("21 days in advance");

            verify(matchRepository, never()).save(any());
        }

        @Test
        @DisplayName("should throw BusinessException when SITE books less than 14 days in advance")
        void shouldThrowWhenSiteBooksTooLate() {
            when(membreService.getById(1L)).thenReturn(organisateurSite);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(10))
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatThrownBy(() -> matchService.create(match, 1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("14 days in advance");

            verify(matchRepository, never()).save(any());
        }

        @Test
        @DisplayName("should throw BusinessException when LIBRE books less than 5 days in advance")
        void shouldThrowWhenLibreBooksTooLate() {
            when(membreService.getById(1L)).thenReturn(organisateurLibre);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(3))
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatThrownBy(() -> matchService.create(match, 1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("5 days in advance");

            verify(matchRepository, never()).save(any());
        }

        @Test
        @DisplayName("should allow GLOBAL to book exactly 21 days in advance")
        void shouldAllowGlobalToBookExactly21Days() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);
            when(matchRepository.findByTerrainIdAndDateAndStatutNot(any(), any(), any())).thenReturn(List.of());
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(paiementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Match match = Match.builder()
                    .date(LocalDate.now().plusDays(21))
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatCode(() -> matchService.create(match, 1L, 1L))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("should throw BusinessException when slot already taken on same date")
        void shouldThrowWhenSlotAlreadyTaken() {
            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);

            LocalDate matchDate = LocalDate.now().plusDays(25);

            Match existingMatch = Match.builder()
                    .terrain(terrain)
                    .date(matchDate)
                    .heureDebut(LocalTime.of(15, 0))
                    .heureFin(LocalTime.of(16, 30))
                    .statut(StatutMatch.PLANIFIE)
                    .build();

            when(matchRepository.findByTerrainIdAndDateAndStatutNot(any(), any(), any()))
                    .thenReturn(List.of(existingMatch));

            Match newMatch = Match.builder()
                    .date(matchDate)
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatThrownBy(() -> matchService.create(newMatch, 1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("already booked");

            verify(matchRepository, never()).save(any());
        }

        @Test
        @DisplayName("should throw BusinessException when site is closed on match date")
        void shouldThrowWhenSiteIsClosed() {
            LocalDate closedDate = LocalDate.now().plusDays(25);

            JourFermeture jourFermeture = JourFermeture.builder()
                    .date(closedDate)
                    .raison("Maintenance")
                    .global(false)
                    .site(site)
                    .build();

            site.setJoursFermeture(List.of(jourFermeture));

            when(membreService.getById(1L)).thenReturn(organisateurGlobal);
            when(terrainService.getById(1L)).thenReturn(terrain);
            when(membreService.hasOutstandingBalance(1L)).thenReturn(false);
            when(membreService.hasActivePenalty(1L)).thenReturn(false);

            Match match = Match.builder()
                    .date(closedDate)
                    .heureDebut(LocalTime.of(15, 0))
                    .typeMatch(TypeMatch.PRIVE)
                    .build();

            assertThatThrownBy(() -> matchService.create(match, 1L, 1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("closed");

            verify(matchRepository, never()).save(any());
        }
    }

    // ================================================================
    // GET
    // ================================================================
    @Nested
    @DisplayName("getById()")
    class GetTests {

        @Test
        @DisplayName("should return match when id exists")
        void shouldReturnMatchById() {
            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPrive));

            Match result = matchService.getById(1L);

            assertThat(result).isNotNull();
            assertThat(result.getTypeMatch()).isEqualTo(TypeMatch.PRIVE);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when id not found")
        void shouldThrowWhenMatchNotFound() {
            when(matchRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> matchService.getById(99L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("should return only PUBLIC PLANIFIE matches")
        void shouldReturnOnlyPublicAvailableMatches() {
            when(matchRepository.findByTypeMatchAndStatut(TypeMatch.PUBLIC, StatutMatch.PLANIFIE))
                    .thenReturn(List.of(matchPublic));

            List<Match> result = matchService.getPublicAvailableMatches();

            assertThat(result).hasSize(1);
            assertThat(result.getFirst().getTypeMatch()).isEqualTo(TypeMatch.PUBLIC);
            assertThat(result.getFirst().getStatut()).isEqualTo(StatutMatch.PLANIFIE);
        }
    }

    // ================================================================
    // CONVERT TO PUBLIC
    // ================================================================
    @Nested
    @DisplayName("convertToPublic()")
    class ConvertToPublicTests {

        @Test
        @DisplayName("should convert PRIVE match to PUBLIC and apply penalty to organizer")
        void shouldConvertPriveToPublic() {
            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPrive));
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            matchService.convertToPublic(1L);

            assertThat(matchPrive.getTypeMatch()).isEqualTo(TypeMatch.PUBLIC);
            assertThat(matchPrive.getDateConversionPublic()).isNotNull();

            verify(membreService, times(1)).addPenalty(matchPrive.getOrganisateur().getId());
        }

        @Test
        @DisplayName("should throw BusinessException when match is already PUBLIC")
        void shouldThrowWhenMatchAlreadyPublic() {
            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPublic));

            assertThatThrownBy(() -> matchService.convertToPublic(1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("already public");

            verify(membreService, never()).addPenalty(any());
        }
    }

    // ================================================================
    // UPDATE MATCH STATUS
    // ================================================================
    @Nested
    @DisplayName("updateMatchStatus()")
    class UpdateMatchStatusTests {

        @Test
        @DisplayName("should set statut to COMPLET when 4 active reservations")
        void shouldSetCompletWhenFull() {
            List<Reservation> reservations = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                reservations.add(Reservation.builder()
                        .statut(StatutReservation.CONFIRMEE)
                        .build());
            }
            matchPrive.setReservations(reservations);

            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPrive));
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            matchService.updateMatchStatus(1L);

            assertThat(matchPrive.getStatut()).isEqualTo(StatutMatch.COMPLET);
        }

        @Test
        @DisplayName("should set statut to PLANIFIE when less than 4 active reservations")
        void shouldSetPlanifieWhenNotFull() {
            matchPrive.setStatut(StatutMatch.COMPLET);

            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPrive));
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            matchService.updateMatchStatus(1L);

            assertThat(matchPrive.getStatut()).isEqualTo(StatutMatch.PLANIFIE);
        }

        @Test
        @DisplayName("should not count cancelled reservations")
        void shouldNotCountCancelledReservations() {
            List<Reservation> reservations = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                reservations.add(Reservation.builder()
                        .statut(StatutReservation.CONFIRMEE)
                        .build());
            }
            reservations.add(Reservation.builder()
                    .statut(StatutReservation.ANNULEE)
                    .build());
            matchPrive.setReservations(reservations);

            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPrive));
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            matchService.updateMatchStatus(1L);

            assertThat(matchPrive.getStatut()).isEqualTo(StatutMatch.PLANIFIE);
        }
    }

    // ================================================================
    // IS MATCH FULL
    // ================================================================
    @Nested
    @DisplayName("isMatchFull()")
    class IsMatchFullTests {

        @Test
        @DisplayName("should return true when match has 4 active reservations")
        void shouldReturnTrueWhenFull() {
            List<Reservation> reservations = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                reservations.add(Reservation.builder()
                        .statut(StatutReservation.CONFIRMEE)
                        .build());
            }
            matchPrive.setReservations(reservations);

            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPrive));

            assertThat(matchService.isMatchFull(1L)).isTrue();
        }

        @Test
        @DisplayName("should return false when match has less than 4 active reservations")
        void shouldReturnFalseWhenNotFull() {
            when(matchRepository.findById(1L)).thenReturn(Optional.of(matchPrive));

            assertThat(matchService.isMatchFull(1L)).isFalse();
        }
    }

    // ================================================================
    // SCHEDULER
    // ================================================================
    @Nested
    @DisplayName("checkAndConvertExpiredPrivateMatches()")
    class SchedulerTests {

        @Test
        @DisplayName("should convert PRIVE PLANIFIE matches scheduled for today with less than 4 active reservations")
        void shouldConvertExpiredPrivateMatches() {
            LocalDate today = LocalDate.now();

            Reservation singleReservation = Reservation.builder()
                    .statut(StatutReservation.CONFIRMEE)
                    .build();

            Match expiredMatch = Match.builder()
                    .terrain(terrain)
                    .organisateur(organisateurGlobal)
                    .date(today)
                    .typeMatch(TypeMatch.PRIVE)
                    .statut(StatutMatch.PLANIFIE)
                    .reservations(new ArrayList<>(List.of(singleReservation, Reservation.builder()
                            .statut(StatutReservation.CONFIRMEE).build())))
                    .build();

            when(matchRepository.findByDateAndStatut(today, StatutMatch.PLANIFIE))
                    .thenReturn(List.of(expiredMatch));
            when(matchRepository.findById(any())).thenReturn(Optional.of(expiredMatch));
            when(matchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            matchService.checkAndConvertExpiredPrivateMatches();

            assertThat(expiredMatch.getTypeMatch()).isEqualTo(TypeMatch.PUBLIC);
            verify(membreService, times(1)).addPenalty(any());
        }

        @Test
        @DisplayName("should NOT convert PRIVE match that is already full — 4 active reservations")
        void shouldNotConvertFullPrivateMatch() {
            LocalDate today = LocalDate.now();

            List<Reservation> fullReservations = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                fullReservations.add(Reservation.builder()
                        .statut(StatutReservation.CONFIRMEE)
                        .build());
            }

            Match fullMatch = Match.builder()
                    .terrain(terrain)
                    .organisateur(organisateurGlobal)
                    .date(today)
                    .typeMatch(TypeMatch.PRIVE)
                    .statut(StatutMatch.PLANIFIE)
                    .reservations(fullReservations)
                    .build();

            when(matchRepository.findByDateAndStatut(today, StatutMatch.PLANIFIE))
                    .thenReturn(List.of(fullMatch));

            matchService.checkAndConvertExpiredPrivateMatches();

            assertThat(fullMatch.getTypeMatch()).isEqualTo(TypeMatch.PRIVE);
            verify(membreService, never()).addPenalty(any());
        }

        @Test
        @DisplayName("should NOT convert PUBLIC match during scheduler run")
        void shouldNotConvertPublicMatch() {
            LocalDate today = LocalDate.now();

            Match publicMatch = Match.builder()
                    .terrain(terrain)
                    .organisateur(organisateurGlobal)
                    .date(today)
                    .typeMatch(TypeMatch.PUBLIC)
                    .statut(StatutMatch.PLANIFIE)
                    .reservations(new ArrayList<>(List.of(Reservation.builder()
                            .statut(StatutReservation.CONFIRMEE).build())))
                    .build();

            when(matchRepository.findByDateAndStatut(today, StatutMatch.PLANIFIE))
                    .thenReturn(List.of(publicMatch));

            matchService.checkAndConvertExpiredPrivateMatches();

            assertThat(publicMatch.getTypeMatch()).isEqualTo(TypeMatch.PUBLIC);
            verify(membreService, never()).addPenalty(any());
        }
    }
}
