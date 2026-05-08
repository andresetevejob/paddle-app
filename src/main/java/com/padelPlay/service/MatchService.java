package com.padelPlay.service;

import com.padelPlay.entity.Match;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface MatchService {
    Match create(Match match, Long organisateurId, Long terrainId);
    Match getById(Long id);
    List<Match> getAll();
    List<Match> getPublicAvailableMatches();
    List<Match> getBySiteId(Long siteId);
    List<Match> getByOrganisateurId(Long organisateurId);
    void convertToPublic(Long matchId);
    void checkAndConvertExpiredPrivateMatches();
    void updateMatchStatus(Long matchId);
    boolean isMatchFull(Long matchId);
    int countActiveReservations(Long matchId);
    boolean isSlotAvailable(Long terrainId, LocalDate date, LocalTime debut, LocalTime fin);
    void delete(Long matchId, String requesterIdentifier, boolean isAdmin);
}
