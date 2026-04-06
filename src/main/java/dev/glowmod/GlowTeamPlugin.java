package dev.glowmod;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.session.GeyserSession;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;

import java.util.ArrayList;
import java.util.List;

public class GlowTeamPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        ProtocolManager protocolManager = ProtocolLibrary.getProtocolManager();

        // 【機能1】行動時（スニーク等）のチラつきを即座に防ぐリスナー
        protocolManager.addPacketListener(new PacketAdapter(this, PacketType.Play.Server.ENTITY_METADATA) {
            @Override
            public void onPacketSending(PacketEvent event) {
                Player observer = event.getPlayer();
                if (!FloodgateApi.getInstance().isFloodgatePlayer(observer.getUniqueId())) return;

                Entity targetEntity = event.getPacket().getEntityModifier(observer.getWorld()).read(0);
                
                // プレイヤー、防具立てのみを対象とする
                if (!(targetEntity instanceof Player || 
                      targetEntity instanceof ArmorStand)) return;
                
                // 「glow_on」という文字列を含むタグが1つでもあれば true
                boolean shouldGlow = targetEntity.getScoreboardTags().stream()
                        .anyMatch(tag -> tag.contains("glow_on"));

                Bukkit.getScheduler().runTaskLater(GlowTeamPlugin.this, () -> {
                    GeyserConnection connection = GeyserApi.api().connectionByUuid(observer.getUniqueId());
                    if (connection instanceof GeyserSession) {
                        GeyserSession session = (GeyserSession) connection;
                        org.geysermc.geyser.entity.type.Entity bedrockEntity;
                        
                        // 自身の場合はgetPlayerEntity、それ以外のエンティティはgetEntityByJavaIdで取得
                        if (observer.getUniqueId().equals(targetEntity.getUniqueId())) {
                            bedrockEntity = session.getPlayerEntity();
                        } else {
                            bedrockEntity = session.getEntityCache().getEntityByJavaId(targetEntity.getEntityId());
                        }

                        if (bedrockEntity != null) {
                            bedrockEntity.setFlag(EntityFlag.SADDLED, shouldGlow);
                            bedrockEntity.updateBedrockMetadata();
                        }
                    }
                }, 1L);
            }
        });

        // 【機能2】コマンド（タグ変更）を自動検知するスマートタイマー（1tickごと）
        new BukkitRunnable() {
            @Override
            public void run() {
                // 対象となるエンティティのリストを作成
                List<Entity> targets = new ArrayList<>(Bukkit.getOnlinePlayers());
                for (World world : Bukkit.getWorlds()) {
                    targets.addAll(world.getEntitiesByClass(ArmorStand.class));
                }

                // 見ている側（オブザーバー）のループ
                for (Player observer : Bukkit.getOnlinePlayers()) {
                    if (!FloodgateApi.getInstance().isFloodgatePlayer(observer.getUniqueId())) continue;

                    GeyserConnection connection = GeyserApi.api().connectionByUuid(observer.getUniqueId());
                    if (connection instanceof GeyserSession) {
                        GeyserSession session = (GeyserSession) connection;
                        
                        // 光る側（ターゲット）のループ
                        for (Entity target : targets) {
                            // 「glow_on」という文字列を含むタグが1つでもあれば true
                            boolean shouldGlow = target.getScoreboardTags().stream()
                                    .anyMatch(tag -> tag.contains("glow_on"));
                            
                            org.geysermc.geyser.entity.type.Entity bedrockEntity;
                            
                            if (observer.getUniqueId().equals(target.getUniqueId())) {
                                bedrockEntity = session.getPlayerEntity();
                            } else {
                                bedrockEntity = session.getEntityCache().getEntityByJavaId(target.getEntityId());
                            }

                            if (bedrockEntity != null) {
                                boolean currentGlow = bedrockEntity.getFlag(EntityFlag.SADDLED);
                                
                                if (currentGlow != shouldGlow) {
                                    bedrockEntity.setFlag(EntityFlag.SADDLED, shouldGlow);
                                    bedrockEntity.updateBedrockMetadata();
                                }
                            }
                        }
                    }
                }
            }
        }.runTaskTimer(this, 0L, 1L);
    }
}