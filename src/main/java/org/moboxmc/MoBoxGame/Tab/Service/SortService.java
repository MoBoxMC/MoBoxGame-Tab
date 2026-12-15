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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 使用主计分板 Team 名控制 1.8 玩家列表顺序。
 *
 * Team 名由随机前缀和递增序号组成；不修改 Team 前缀、后缀或显示名。
 */
public final class SortService {
    private final LibLogger logger;
    private final IntegrationManager integrations;
    private final String teamPrefix;
    private final Map<UUID,TeamAssignment> assignments;
    private final Set<String> managedTeams;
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
        this.assignments = new LinkedHashMap<UUID,TeamAssignment>();
        this.managedTeams = new HashSet<String>();
        this.teamPrefix = "tb" + Integer.toHexString(System.identityHashCode(this) & 0xFFFFFF);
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
        List<Player> sorted = new ArrayList<Player>(onlinePlayers);
        Collections.sort(sorted,comparator(current.getSortSettings()));
        Set<UUID> onlineIds = new HashSet<UUID>();
        Set<String> desiredTeamNames = new HashSet<String>();
        for (int index = 0; index < sorted.size(); index++) {
            Player player = sorted.get(index);
            onlineIds.add(player.getUniqueId());
            String teamName = teamName(index);
            desiredTeamNames.add(teamName);
            applyTeam(player,teamName);
        }
        removeOffline(onlineIds);
        cleanupUnused(desiredTeamNames);
    }

    public void remove(Player player) {
        if (player == null) {
            return;
        }
        TeamAssignment assignment = assignments.remove(player.getUniqueId());
        if (assignment == null) {
            return;
        }
        Team team = mainScoreboard().getTeam(assignment.teamName);
        if (team != null && team.hasEntry(assignment.playerName)) {
            team.removeEntry(assignment.playerName);
        }
    }

    public void clearAll() {
        Scoreboard scoreboard = mainScoreboard();
        if (scoreboard == null) {
            assignments.clear();
            managedTeams.clear();
            return;
        }
        for (TeamAssignment assignment : assignments.values()) {
            Team team = scoreboard.getTeam(assignment.teamName);
            if (team != null && team.hasEntry(assignment.playerName)) {
                team.removeEntry(assignment.playerName);
            }
        }
        assignments.clear();
        for (String teamName : new ArrayList<String>(managedTeams)) {
            Team team = scoreboard.getTeam(teamName);
            if (team != null) {
                team.unregister();
            }
        }
        managedTeams.clear();
    }

    public String getModeName() {
        return settings.getSortSettings().getMode().getConfigValue();
    }

    private Comparator<Player> comparator(final TabSettings.SortSettings sortSettings) {
        final long now = System.currentTimeMillis();
        return new Comparator<Player>() {
            @Override
            public int compare(Player first,Player second) {
                int firstWeight = 0;
                int secondWeight = 0;
                if (sortSettings.getMode() == TabSettings.SortMode.PERMISSION) {
                    firstWeight = permissionWeight(first,sortSettings);
                    secondWeight = permissionWeight(second,sortSettings);
                } else if (sortSettings.getMode() == TabSettings.SortMode.VIP) {
                    firstWeight = compositeWeight(sortSettings,permissionWeight(first,sortSettings),
                            effectiveVipLevel(integrations.getVip(first.getUniqueId()),now));
                    secondWeight = compositeWeight(sortSettings,permissionWeight(second,sortSettings),
                            effectiveVipLevel(integrations.getVip(second.getUniqueId()),now));
                }
                return compareRank(first.getName(),first.getUniqueId(),firstWeight,
                        second.getName(),second.getUniqueId(),secondWeight);
            }
        };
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
    private void applyTeam(Player player,String teamName) {
        TeamAssignment currentAssignment = assignments.get(player.getUniqueId());
        if (currentAssignment != null && teamName.equals(currentAssignment.teamName)) {
            return;
        }
        Scoreboard scoreboard = mainScoreboard();
        if (scoreboard == null) {
            return;
        }
        Team target = scoreboard.getTeam(teamName);
        if (target == null) {
            try {
                target = scoreboard.registerNewTeam(teamName);
                target.setDisplayName(teamName);
                managedTeams.add(teamName);
            } catch (IllegalArgumentException e) {
                logger.warn("创建 Tab 排序 Team 失败：" + teamName + " / " + e.getMessage());
                return;
            }
        } else if (!managedTeams.contains(teamName)) {
            logger.warn("Tab 排序 Team 名称已被占用：" + teamName);
            return;
        }
        if (currentAssignment != null) {
            Team oldTeam = scoreboard.getTeam(currentAssignment.teamName);
            if (oldTeam != null && oldTeam.hasEntry(currentAssignment.playerName)) {
                oldTeam.removeEntry(currentAssignment.playerName);
            }
        }
        if (!target.hasEntry(player.getName())) {
            target.addEntry(player.getName());
        }
        assignments.put(player.getUniqueId(),new TeamAssignment(teamName,player.getName()));
    }

    private void removeOffline(Set<UUID> onlineIds) {
        Scoreboard scoreboard = mainScoreboard();
        if (scoreboard == null) {
            return;
        }
        Iterator<Map.Entry<UUID,TeamAssignment>> iterator = assignments.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID,TeamAssignment> entry = iterator.next();
            if (onlineIds.contains(entry.getKey())) {
                continue;
            }
            TeamAssignment assignment = entry.getValue();
            Team team = scoreboard.getTeam(assignment.teamName);
            if (team != null && team.hasEntry(assignment.playerName)) {
                team.removeEntry(assignment.playerName);
            }
            iterator.remove();
        }
    }

    private void cleanupUnused(Set<String> desiredTeamNames) {
        Scoreboard scoreboard = mainScoreboard();
        if (scoreboard == null) {
            managedTeams.clear();
            return;
        }
        Iterator<String> iterator = managedTeams.iterator();
        while (iterator.hasNext()) {
            String teamName = iterator.next();
            if (desiredTeamNames.contains(teamName)) {
                continue;
            }
            Team team = scoreboard.getTeam(teamName);
            if (team != null) {
                team.unregister();
            }
            iterator.remove();
        }
    }

    private String teamName(int index) {
        return teamPrefix + String.format(Locale.ROOT,"%08d",index);
    }

    private Scoreboard mainScoreboard() {
        try {
            return Bukkit.getScoreboardManager().getMainScoreboard();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static final class TeamAssignment {
        private final String teamName;
        private final String playerName;

        private TeamAssignment(String teamName,String playerName) {
            this.teamName = teamName;
            this.playerName = playerName;
        }
    }
}