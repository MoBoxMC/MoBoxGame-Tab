package org.moboxmc.MoBoxGame.Tab.Service;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.Integration.IntegrationManager;
import org.moboxmc.MoBoxGame.Tab.Integration.VipApiHook;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 使用每个查看者当前计分板上的 Team 名控制 1.8 玩家列表顺序。
 *
 * 只创建和清理 tbtab 前缀及旧版 tb+6位十六进制+8位序号的托管 Team，
 * 不修改第三方 Objective、分数或 Team。
 */
public final class SortService {
    static final String TEAM_PREFIX = "tbtab";
    private static final String LEGACY_TEAM_PREFIX = "tb";
    private static final int LEGACY_HEX_LENGTH = 6;
    private static final int LEGACY_SEQUENCE_LENGTH = 8;

    private final LibLogger logger;
    private final IntegrationManager integrations;
    private final Map<UUID,Scoreboard> viewerBoards;
    private final Map<Scoreboard,BoardState> boardStates;
    private volatile TabSettings settings;

    public SortService(LibLogger logger,TabSettings settings,IntegrationManager integrations) {
        if (logger == null) {
            throw new IllegalArgumentException("日志接口不能为空");
        }
        if (integrations == null) {
            throw new IllegalArgumentException("IntegrationManager 不能为空");
        }
        this.logger = logger;
        this.integrations = integrations;
        this.settings = settings;
        this.viewerBoards = new LinkedHashMap<UUID,Scoreboard>();
        this.boardStates = new IdentityHashMap<Scoreboard,BoardState>();
    }

    public void reload(TabSettings newSettings) {
        this.settings = newSettings;
    }

    public void apply(List<Player> onlinePlayers) {
        TabSettings current = settings;
        if (current.getSortSettings().getMode() == TabSettings.SortMode.NONE) {
            clearAll();
            return;
        }
        if (onlinePlayers == null || onlinePlayers.isEmpty()) {
            clearAll();
            return;
        }
        long now = System.currentTimeMillis();
        Map<UUID,Player> playersById = new LinkedHashMap<UUID,Player>();
        Set<String> onlineNames = new HashSet<String>();
        Set<UUID> onlineIds = new HashSet<UUID>();
        Set<Scoreboard> currentBoards = Collections.newSetFromMap(
                new IdentityHashMap<Scoreboard,Boolean>());
        List<RankedPlayer> rankedPlayers = new ArrayList<RankedPlayer>();
        for (Player player : onlinePlayers) {
            if (player == null) {
                continue;
            }
            UUID playerId = player.getUniqueId();
            playersById.put(playerId,player);
            onlineIds.add(playerId);
            onlineNames.add(player.getName());
            Scoreboard board = scoreboardOf(player);
            if (board != null) {
                currentBoards.add(board);
                viewerBoards.put(playerId,board);
            }
            rankedPlayers.add(new RankedPlayer(player.getName(),playerId,
                    sortWeight(player,current.getSortSettings(),now)));
        }
        pruneViewerBoards(onlineIds);
        cleanupUnusedBoards(currentBoards);
        cleanupUnusedMainBoard(currentBoards);

        List<RankedPlayer> sortedRanks = sortRanks(rankedPlayers);
        List<Player> sortedPlayers = new ArrayList<Player>();
        for (RankedPlayer rank : sortedRanks) {
            Player player = playersById.get(rank.getPlayerId());
            if (player != null) {
                sortedPlayers.add(player);
            }
        }
        for (Scoreboard board : currentBoards) {
            applyBoard(board,sortedPlayers,onlineNames);
        }
    }

    public void remove(Player player) {
        if (player == null) {
            return;
        }
        Scoreboard board = viewerBoards.remove(player.getUniqueId());
        if (board != null && !isUsedByOtherViewer(board,player.getUniqueId())) {
            cleanupBoard(board);
        }
    }

    public void clearAll() {
        Set<Scoreboard> boards = Collections.newSetFromMap(
                new IdentityHashMap<Scoreboard,Boolean>());
        boards.addAll(boardStates.keySet());
        boards.addAll(viewerBoards.values());
        Scoreboard main = mainScoreboard();
        if (main != null) {
            boards.add(main);
        }
        try {
            for (Player player : Bukkit.getOnlinePlayers()) {
                Scoreboard board = scoreboardOf(player);
                if (board != null) {
                    boards.add(board);
                }
            }
        } catch (Exception ignored) {
            //服务端关闭阶段无法枚举在线玩家时只清理已跟踪计分板
        }
        for (Scoreboard board : new ArrayList<Scoreboard>(boards)) {
            cleanupBoard(board);
        }
        viewerBoards.clear();
        boardStates.clear();
    }

    public String getModeName() {
        return settings.getSortSettings().getMode().getConfigValue();
    }

    private int sortWeight(Player player,TabSettings.SortSettings sortSettings,long now) {
        if (sortSettings.getMode() == TabSettings.SortMode.PLAYER_NAME) {
            return 0;
        }
        int permissionWeight = permissionWeight(player,sortSettings);
        if (sortSettings.getMode() == TabSettings.SortMode.VIP) {
            return compositeWeight(sortSettings,permissionWeight,
                    effectiveVipLevel(integrations.getVip(player.getUniqueId()),now));
        }
        return permissionWeight;
    }

    static List<RankedPlayer> sortRanks(List<RankedPlayer> ranks) {
        List<RankedPlayer> sorted = new ArrayList<RankedPlayer>(ranks);
        Collections.sort(sorted,new Comparator<RankedPlayer>() {
            @Override
            public int compare(RankedPlayer first,RankedPlayer second) {
                return compareRank(first.getName(),first.getPlayerId(),first.getWeight(),
                        second.getName(),second.getPlayerId(),second.getWeight());
            }
        });
        return sorted;
    }

    static int compositeWeight(TabSettings.SortSettings sortSettings,int permissionWeight,
                               int vipLevel) {
        int vipWeight = 0;
        if (vipLevel > 0) {
            Integer configured = sortSettings.getVipLevelWeights().get(Integer.valueOf(vipLevel));
            if (configured != null) {
                vipWeight = configured.intValue();
            }
        }
        return permissionWeight + vipWeight;
    }

    static int effectiveVipLevel(VipApiHook.VipValue vip,long now) {
        return vip != null && vip.isActive(now) ? vip.getLevel() : 0;
    }

    static int compareRank(String firstName,UUID firstId,int firstWeight,
                           String secondName,UUID secondId,int secondWeight) {
        if (firstWeight != secondWeight) {
            return firstWeight > secondWeight ? -1 : 1;
        }
        int nameResult = firstName.compareToIgnoreCase(secondName);
        if (nameResult != 0) {
            return nameResult;
        }
        return firstId.toString().compareTo(secondId.toString());
    }

    private int permissionWeight(Player player,TabSettings.SortSettings sortSettings) {
        int best = sortSettings.getDefaultWeight();
        for (Map.Entry<String,Integer> entry : sortSettings.getPermissionWeights().entrySet()) {
            if (player.hasPermission(entry.getKey()) && entry.getValue() > best) {
                best = entry.getValue();
            }
        }
        return best;
    }

    private void applyBoard(Scoreboard board,List<Player> sortedPlayers,Set<String> onlineNames) {
        BoardState state = boardStates.get(board);
        if (state == null) {
            state = new BoardState();
            boardStates.put(board,state);
        }
        List<String> sortedNames = new ArrayList<String>(sortedPlayers.size());
        Set<String> protectedEntries = new HashSet<String>();
        for (Player player : sortedPlayers) {
            String playerName = player.getName();
            sortedNames.add(playerName);
            Team existing = board.getEntryTeam(playerName);
            if (existing != null && !isManagedTeamName(existing.getName())) {
                protectedEntries.add(playerName);
            }
        }
        List<TeamPlacement> placements = buildPlacements(sortedNames,protectedEntries,TEAM_PREFIX);
        Set<String> desiredTeamNames = new HashSet<String>();
        for (TeamPlacement placement : placements) {
            desiredTeamNames.add(placement.getTeamName());
        }
        for (Team team : new ArrayList<Team>(board.getTeams())) {
            String teamName = team.getName();
            if (!isManagedTeamName(teamName)) {
                continue;
            }
            if (!desiredTeamNames.contains(teamName)) {
                state.managedTeams.remove(teamName);
                team.unregister();
                continue;
            }
            state.managedTeams.add(teamName);
            for (String entry : new ArrayList<String>(team.getEntries())) {
                if (!onlineNames.contains(entry)) {
                    team.removeEntry(entry);
                }
            }
        }
        for (TeamPlacement placement : placements) {
            String playerName = placement.getPlayerName();
            String teamName = placement.getTeamName();
            Team existing = board.getEntryTeam(playerName);
            if (existing != null && !isManagedTeamName(existing.getName())) {
                continue;
            }
            Team target = board.getTeam(teamName);
            if (target == null) {
                try {
                    target = board.registerNewTeam(teamName);
                } catch (IllegalArgumentException e) {
                    logger.warn("创建 Tab 排序 Team 失败：" + teamName + " / " + e.getMessage());
                    continue;
                }
            } else if (!isManagedTeamName(target.getName())) {
                continue;
            }
            if (existing != null && !existing.getName().equals(teamName)
                    && isManagedTeamName(existing.getName())) {
                existing.removeEntry(playerName);
            }
            if (!target.hasEntry(playerName)) {
                target.addEntry(playerName);
            }
            state.managedTeams.add(teamName);
        }
    }

    static List<TeamPlacement> buildPlacements(List<String> sortedPlayerNames,
                                               Set<String> protectedEntries,String teamPrefix) {
        List<TeamPlacement> placements = new ArrayList<TeamPlacement>();
        if (sortedPlayerNames == null || sortedPlayerNames.isEmpty()) {
            return placements;
        }
        Set<String> placed = new HashSet<String>();
        for (int index = 0; index < sortedPlayerNames.size(); index++) {
            String playerName = sortedPlayerNames.get(index);
            if (playerName == null || playerName.isEmpty()
                    || (protectedEntries != null && protectedEntries.contains(playerName))
                    || !placed.add(playerName)) {
                continue;
            }
            placements.add(new TeamPlacement(teamName(teamPrefix,index),playerName));
        }
        return placements;
    }

    static String teamName(String teamPrefix,int index) {
        return teamPrefix + String.format(Locale.ROOT,"%09d",index);
    }

    static boolean isManagedTeamName(String teamName) {
        return isCurrentManagedTeamName(teamName) || isLegacyManagedTeamName(teamName);
    }

    private static boolean isCurrentManagedTeamName(String teamName) {
        if (teamName == null || !teamName.startsWith(TEAM_PREFIX)
                || teamName.length() != TEAM_PREFIX.length() + 9) {
            return false;
        }
        for (int index = TEAM_PREFIX.length(); index < teamName.length(); index++) {
            if (!isAsciiDigit(teamName.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLegacyManagedTeamName(String teamName) {
        if (teamName == null
                || teamName.length() != 2 + LEGACY_HEX_LENGTH + LEGACY_SEQUENCE_LENGTH
                || !teamName.startsWith(LEGACY_TEAM_PREFIX)) {
            return false;
        }
        int hexStart = LEGACY_TEAM_PREFIX.length();
        int sequenceStart = hexStart + LEGACY_HEX_LENGTH;
        for (int index = hexStart; index < sequenceStart; index++) {
            char current = teamName.charAt(index);
            if (!isAsciiDigit(current) && (current < 'a' || current > 'f')) {
                return false;
            }
        }
        for (int index = sequenceStart; index < teamName.length(); index++) {
            if (!isAsciiDigit(teamName.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAsciiDigit(char current) {
        return current >= '0' && current <= '9';
    }

    private void pruneViewerBoards(Set<UUID> onlineIds) {
        Iterator<Map.Entry<UUID,Scoreboard>> iterator = viewerBoards.entrySet().iterator();
        while (iterator.hasNext()) {
            if (!onlineIds.contains(iterator.next().getKey())) {
                iterator.remove();
            }
        }
    }

    private void cleanupUnusedBoards(Set<Scoreboard> currentBoards) {
        List<Scoreboard> stale = new ArrayList<Scoreboard>();
        for (Scoreboard board : boardStates.keySet()) {
            if (!currentBoards.contains(board)) {
                stale.add(board);
            }
        }
        for (Scoreboard board : stale) {
            cleanupBoard(board);
        }
    }

    private void cleanupUnusedMainBoard(Set<Scoreboard> currentBoards) {
        Scoreboard main = mainScoreboard();
        if (main != null && !currentBoards.contains(main)) {
            //主计分板可能保留旧版 Team；没有查看者使用时一并清理
            cleanupBoard(main);
        }
    }

    private void cleanupBoard(Scoreboard board) {
        if (board == null) {
            return;
        }
        try {
            for (Team team : new ArrayList<Team>(board.getTeams())) {
                if (isManagedTeamName(team.getName())) {
                    team.unregister();
                }
            }
        } catch (Exception e) {
            logger.warn("清理 Tab 排序 Team 失败：" + e.getMessage());
        } finally {
            boardStates.remove(board);
        }
    }

    private boolean isUsedByOtherViewer(Scoreboard board,UUID playerId) {
        try {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online == null || online.getUniqueId().equals(playerId)) {
                    continue;
                }
                if (scoreboardOf(online) == board) {
                    return true;
                }
            }
        } catch (Exception ignored) {
            //服务端关闭阶段无法确认共享关系时保留计分板，由 clearAll 统一清理
            return true;
        }
        return false;
    }

    private Scoreboard scoreboardOf(Player player) {
        try {
            return player.getScoreboard();
        } catch (Exception e) {
            logger.warn("读取玩家当前计分板失败：" + player.getName() + " / " + e.getMessage());
            return null;
        }
    }

    private Scoreboard mainScoreboard() {
        try {
            return Bukkit.getScoreboardManager().getMainScoreboard();
        } catch (Exception ignored) {
            return null;
        }
    }

    static final class RankedPlayer {
        private final String name;
        private final UUID playerId;
        private final int weight;

        RankedPlayer(String name,UUID playerId,int weight) {
            this.name = name;
            this.playerId = playerId;
            this.weight = weight;
        }

        public String getName() {
            return name;
        }

        public UUID getPlayerId() {
            return playerId;
        }

        public int getWeight() {
            return weight;
        }
    }

    static final class TeamPlacement {
        private final String teamName;
        private final String playerName;

        TeamPlacement(String teamName,String playerName) {
            this.teamName = teamName;
            this.playerName = playerName;
        }

        public String getTeamName() {
            return teamName;
        }

        public String getPlayerName() {
            return playerName;
        }
    }

    private static final class BoardState {
        private final Set<String> managedTeams = new HashSet<String>();
    }
}