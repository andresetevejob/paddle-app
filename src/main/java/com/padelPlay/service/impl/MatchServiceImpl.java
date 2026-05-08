package com.padelPlay.service.impl;

import com.padelPlay.entity.Match;
import com.padelPlay.entity.Membre;
import com.padelPlay.entity.Paiement;
import com.padelPlay.entity.Reservation;
import com.padelPlay.entity.Terrain;
import com.padelPlay.entity.enums.StatutMatch;
import com.padelPlay.entity.enums.StatutPaiement;
import com.padelPlay.entity.enums.StatutReservation;
import com.padelPlay.entity.enums.TypeMatch;
import com.padelPlay.exception.BusinessException;
import com.padelPlay.exception.ResourceNotFoundException;
import com.padelPlay.repository.MatchRepository;
import com.padelPlay.repository.PaiementRepository;
import com.padelPlay.repository.ReservationRepository;
import com.padelPlay.service.MatchService;
import com.padelPlay.service.MembreService;
import com.padelPlay.service.TerrainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatchServiceImpl implements MatchService {

    private static final int MAX_PLAYERS     = 4;
    private static final double MATCH_PRICE  = 60.0;

    private final MatchRepository matchRepository;
    private final ReservationRepository reservationRepository;
    private final PaiementRepository paiementRepository;
    private final MembreService membreService;
    private final TerrainService terrainService;

    @Override
    @Transactional
    public Match create(Match match, Long organisateurId, Long terrainId) {
        Membre organisateur = membreService.getById(organisateurId);
        Terrain terrain     = terrainService.getById(terrainId);

        if (membreService.hasOutstandingBalance(organisateurId)) {
            throw new BusinessException("Member has an outstanding balance and cannot create a match");
        }

        if (membreService.hasActivePenalty(organisateurId)) {
            throw new BusinessException("Member has an active penalty and cannot create a match");
        }

        validateBookingDelay(organisateur, match.getDate());
        validateSiteNotClosed(terrain, match.getDate());

        LocalTime heureFin = match.getHeureDebut()
                .plusMinutes(terrain.getSite().getDureeMatchMinutes());
        match.setHeureFin(heureFin);

        validateSiteOpeningHours(terrain, match.getHeureDebut(), heureFin);

        if (!isSlotAvailable(terrainId, match.getDate(), match.getHeureDebut(), heureFin)) {
            throw new BusinessException("This slot is already booked on terrain : " + terrainId);
        }

        match.setOrganisateur(organisateur);
        match.setTerrain(terrain);
        match.setPrixTotal(MATCH_PRICE);
        match.setPrixParJoueur(MATCH_PRICE / MAX_PLAYERS);
        match.setStatut(StatutMatch.PLANIFIE);

        Match savedMatch = matchRepository.save(match);

        // Creer automatiquement une reservation pour l'organisateur
        Reservation reservation = Reservation.builder()
                .match(savedMatch)
                .membre(organisateur)
                .statut(StatutReservation.EN_ATTENTE)
                .build();
        reservation = reservationRepository.save(reservation);

        // Creer le paiement associe pour l'organisateur
        Paiement paiement = Paiement.builder()
                .reservation(reservation)
                .montant(savedMatch.getPrixParJoueur())
                .statut(StatutPaiement.EN_ATTENTE)
                .build();
        paiementRepository.save(paiement);

        log.info("Match created by member {} on terrain {} at {} with automatic reservation",
                organisateurId, terrainId, match.getDate());

        return savedMatch;
    }

    @Override
    public Match getById(Long id) {
        return matchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ce match n'existe plus."));
    }

    @Override
    public List<Match> getAll() {
        return matchRepository.findAll();
    }

    @Override
    public List<Match> getPublicAvailableMatches() {
        return matchRepository.findByTypeMatchAndStatut(
                TypeMatch.PUBLIC,
                StatutMatch.PLANIFIE
        );
    }

    @Override
    public List<Match> getBySiteId(Long siteId) {
        return matchRepository.findByTerrainSiteId(siteId);
    }

    @Override
    public List<Match> getByOrganisateurId(Long organisateurId) {
        return matchRepository.findByOrganisateurId(organisateurId);
    }

    @Override
    @Transactional
    public void convertToPublic(Long matchId) {
        Match match = getById(matchId);

        if (match.getTypeMatch() == TypeMatch.PUBLIC) {
            throw new BusinessException("Match is already public");
        }

        match.setTypeMatch(TypeMatch.PUBLIC);
        match.setDateConversionPublic(java.time.LocalDateTime.now());
        matchRepository.save(match);

        membreService.addPenalty(match.getOrganisateur().getId());

        log.info("Match {} converted to public, penalty applied to organizer {}",
                matchId, match.getOrganisateur().getId());
    }

    @Override
    @Transactional
    public void checkAndConvertExpiredPrivateMatches() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);

        List<Match> expiredMatches = matchRepository
                .findByDateAndStatut(tomorrow, StatutMatch.PLANIFIE)
                .stream()
                .filter(m -> m.getTypeMatch() == TypeMatch.PRIVE)
                .filter(m -> countActiveReservations(m) < MAX_PLAYERS)
                .toList();

        expiredMatches.forEach(m -> convertToPublic(m.getId()));

        log.info("Scheduler : {} private match(es) converted to public", expiredMatches.size());
    }

    @Override
    public void updateMatchStatus(Long matchId) {
        Match match = getById(matchId);
        long activeCount = countActiveReservations(match);

        if (activeCount >= MAX_PLAYERS) {
            match.setStatut(StatutMatch.COMPLET);
        } else {
            match.setStatut(StatutMatch.PLANIFIE);
        }

        matchRepository.save(match);
    }

    @Override
    public boolean isMatchFull(Long matchId) {
        Match match = getById(matchId);
        return countActiveReservations(match) >= MAX_PLAYERS;
    }

    @Override
    public int countActiveReservations(Long matchId) {
        Match match = getById(matchId);
        return countActiveReservations(match);
    }

    @Override
    public boolean isSlotAvailable(Long terrainId, LocalDate date, LocalTime debut, LocalTime fin) {
        List<Match> existing = matchRepository.findByTerrainIdAndDateAndStatutNot(terrainId, date, StatutMatch.ANNULE);

        for (Match m : existing) {
            if (m.getHeureDebut().isBefore(fin) && debut.isBefore(m.getHeureFin())) {
                return false;
            }
        }
        return true;
    }

    @Override
    @Transactional
    public void delete(Long matchId, String requesterIdentifier, boolean isAdmin) {
        Match match = getById(matchId);

        if (!isAdmin && !match.getOrganisateur().getMatricule().equals(requesterIdentifier)) {
            throw new AccessDeniedException("Vous n'avez pas le droit de supprimer ce match.");
        }

        long activeReservations = countActiveReservations(match);
        if (activeReservations > 1) {
            throw new DataIntegrityViolationException("Impossible de supprimer ce match car il est lié à d'autres données (réservations, participants).");
        }

        try {
            matchRepository.delete(match);
            matchRepository.flush();
        } catch (DataIntegrityViolationException e) {
            log.error("Erreur d'intégrité lors de la suppression du match {}", matchId, e);
            throw new DataIntegrityViolationException("Impossible de supprimer ce match car il est lié à d'autres données.");
        }
    }

    private int countActiveReservations(Match match) {
        if (match.getReservations() == null) {
            return 0;
        }
        return (int) match.getReservations().stream()
                .filter(r -> r.getStatut() == StatutReservation.CONFIRMEE)
                .count();
    }

    private void validateBookingDelay(Membre membre, LocalDate matchDate) {
        LocalDate today = LocalDate.now();
        long daysUntilMatch = today.until(matchDate).getDays();

        int requiredDays = switch (membre.getTypeMembre()) {
            case GLOBAL -> 21;
            case SITE   -> 14;
            case LIBRE  -> 5;
        };

        if (daysUntilMatch < requiredDays) {
            throw new BusinessException(
                    "Member type " + membre.getTypeMembre() +
                            " must book at least " + requiredDays + " days in advance"
            );
        }
    }

    private void validateSiteNotClosed(Terrain terrain, LocalDate date) {
        if (terrain.getSite().getJoursFermeture() == null) {
            return;
        }

        boolean isClosed = terrain.getSite().getJoursFermeture()
                .stream()
                .anyMatch(j -> j.getDate().equals(date));

        if (isClosed) {
            throw new BusinessException("The site is closed on : " + date);
        }
    }

    private void validateSiteOpeningHours(Terrain terrain, LocalTime debut, LocalTime fin) {
        LocalTime ouverture = terrain.getSite().getHeureOuverture();
        LocalTime fermeture = terrain.getSite().getHeureFermeture();

        if (debut.isBefore(ouverture) || fin.isAfter(fermeture)) {
            throw new BusinessException("This time slot is outside site opening hours");
        }
    }
}
