package com.padelPlay.service.impl;

import com.padelPlay.entity.Match;
import com.padelPlay.entity.Membre;
import com.padelPlay.entity.Paiement;
import com.padelPlay.entity.Reservation;
import com.padelPlay.entity.enums.*;
import com.padelPlay.exception.BusinessException;
import com.padelPlay.exception.ResourceNotFoundException;
import com.padelPlay.repository.PaiementRepository;
import com.padelPlay.repository.ReservationRepository;
import com.padelPlay.service.MatchService;
import com.padelPlay.service.MembreService;
import com.padelPlay.service.ReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationServiceImpl implements ReservationService {

    private final ReservationRepository reservationRepository;
    private final PaiementRepository paiementRepository;
    private final MatchService matchService;
    private final MembreService membreService;

    @Override
    @Transactional
    public Reservation create(Long matchId, Long membreId, Long requesterId) {
        Match match = matchService.getById(matchId);
        Membre membre = membreService.getById(membreId);

        // règle : match doit être PLANIFIE
        if (match.getStatut() == StatutMatch.COMPLET) {
            throw new BusinessException("Match is already full");
        }
        if (match.getStatut() == StatutMatch.ANNULE) {
            throw new BusinessException("Match is cancelled");
        }

        // règle : le membre ne peut pas déjà être inscrit
        if (reservationRepository.existsByMatchIdAndMembreId(matchId, membreId)) {
            throw new BusinessException("Member is already registered in this match");
        }

        // règle : pénalité active bloque la réservation
        if (membreService.hasActivePenalty(membreId)) {
            throw new BusinessException("Member has an active penalty");
        }

        // règle : solde dû bloque la réservation
        if (membreService.hasOutstandingBalance(membreId)) {
            throw new BusinessException("Member has an outstanding balance");
        }

        // règle : match privé → seul l'organisateur peut ajouter des joueurs
        // requesterId = celui qui fait la requête (doit être l'organisateur)
        if (match.getTypeMatch() == TypeMatch.PRIVE
                && !match.getOrganisateur().getId().equals(requesterId)) {
            throw new BusinessException("Private match : only the organizer can add players");
        }

        // règle : membre SITE ne peut réserver que sur son site
        if (membre.getTypeMembre() == TypeMembre.SITE) {
            Long membreSiteId = membre.getSite().getId();
            Long matchSiteId = match.getTerrain().getSite().getId();
            if (!membreSiteId.equals(matchSiteId)) {
                throw new BusinessException("SITE member can only book on their own site");
            }
        }

        Reservation reservation = Reservation.builder()
                .match(match)
                .membre(membre)
                .statut(StatutReservation.EN_ATTENTE)
                .build();

        reservation = reservationRepository.save(reservation);

        // créer le paiement associé automatiquement
        Paiement paiement = Paiement.builder()
                .reservation(reservation)
                .montant(match.getPrixParJoueur())
                .statut(StatutPaiement.EN_ATTENTE)
                .build();

        paiementRepository.save(paiement);

        log.info("Reservation created for member {} on match {}", membreId, matchId);

        return reservation;
    }

    @Override
    public Reservation getById(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found with id : " + id));
    }

    @Override
    public List<Reservation> getByMatchId(Long matchId) {
        return reservationRepository.findByMatchId(matchId);
    }

    @Override
    public List<Reservation> getByMembreId(Long membreId) {
        return reservationRepository.findByMembreId(membreId);
    }

    @Override
    @Transactional
    public void cancel(Long reservationId) {
        Reservation reservation = getById(reservationId);

        if (reservation.getStatut() == StatutReservation.ANNULEE) {
            throw new BusinessException("Reservation is already cancelled");
        }

        reservation.setStatut(StatutReservation.ANNULEE);
        reservationRepository.save(reservation);

        // rembourser si déjà payé
        Paiement paiement = reservation.getPaiement();
        if (paiement != null && paiement.getStatut() == StatutPaiement.PAYE) {
            paiement.setStatut(StatutPaiement.REMBOURSE);
            paiementRepository.save(paiement);
        }

        // mettre à jour le statut du match en fonction du nombre de réservations actives
        matchService.updateMatchStatus(reservation.getMatch().getId());

        log.info("Reservation {} cancelled", reservationId);
    }

    @Override
    @Transactional
    public void confirm(Long reservationId) {
        Reservation reservation = getById(reservationId);

        if (reservation.getStatut() == StatutReservation.CONFIRMEE) {
            throw new BusinessException("Reservation is already confirmed");
        }

        reservation.setStatut(StatutReservation.CONFIRMEE);
        reservationRepository.save(reservation);

        // mettre à jour le statut du match en fonction du nombre de réservations actives
        matchService.updateMatchStatus(reservation.getMatch().getId());

        log.info("Reservation {} confirmed", reservationId);
    }
}
