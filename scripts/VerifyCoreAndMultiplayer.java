import com.badlogic.gdx.graphics.g3d.model.data.ModelMesh;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.frostember.game.data.RaceSkillDef;
import com.frostember.game.data.StoryCampaignData;
import com.frostember.game.entities.GameEntities;
import com.frostember.game.graphics3d.F3dModelLoader;
import com.frostember.game.world.DungeonMap;
import com.frostember.shared.model.*;
import com.frostember.shared.net.ArenaServer;
import com.frostember.shared.net.Protocol;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * End-to-end verification suite covering:
 * - 6 Races & 15 Hybrid Rune combos
 * - Zero guns, Ice-only magic, Physical/Fire melee
 * - 8 Equipment Slots, Set Bonuses, Blue Gems & SaveData serialization
 * - 12 Story Levels & Dungeon room connectivity
 * - Live TCP ArenaServer + multi-client PvP sync
 */
public class VerifyCoreAndMultiplayer {
    public static void main(String[] args) throws Exception {
        // 1. Verify 6 Races & Hybrid Titles
        assertTrue(RaceType.values().length == 6, "Expected exactly 6 races");
        assertTrue(RaceType.ANGEL.canFly, "Angel must fly");
        assertTrue(!RaceType.SHARK.canFly, "Shark should not fly");
        for (RaceType a : RaceType.values()) {
            assertTrue(RaceSkillDef.getSkills(a).length == 4, "4 active skills for " + a);
            assertTrue(RaceSkillDef.getPassives(a).length == 3, "3 passives for " + a);
            for (RaceSkillDef.SkillInfo sk : RaceSkillDef.getSkills(a)) {
                assertTrue(
                    sk.element == ElementType.PHYSICAL
                    || sk.element == ElementType.FIRE_MELEE
                    || sk.element == ElementType.ICE_MAGIC
                    || sk.element == ElementType.SHIELD,
                    "Disallowed skill element: " + sk.element
                );
            }
            for (RaceType b : RaceType.values()) {
                if (a != b) {
                    String title = RaceType.getHybridTitle(a, b);
                    assertTrue(title != null && !title.isEmpty(), "Hybrid title missing");
                }
            }
        }

        // 2. Verify Zero Guns & 8 Gear Slots & SaveData Roundtrip
        for (WeaponArchetype arch : WeaponArchetype.values()) {
            String t = arch.title.toLowerCase();
            assertTrue(
                !t.contains("gun") && !t.contains("rifle") && !t.contains("pistol") && !t.contains("shotgun"),
                "Gun found: " + arch.title
            );
            if (arch.isRangedIce()) {
                assertTrue(arch.defaultElement == ElementType.ICE_MAGIC, "Ranged magic must be Ice only");
            }
        }

        SaveData save = new SaveData();
        save.selectedRace = RaceType.WARRIOR;
        save.hybridRune = RaceType.MAGE;
        save.unlockedPets.add(PetType.FROST_WISP);
        save.equippedPet = PetType.FROST_WISP;
        GearGenerator.populateStarterLoadout(save);
        save.equipped.get(GearSlot.WEAPON).enchant = EnchantType.HELLFIRE;
        save.realTimeShadows = false;
        save.dynamicLights = true;
        save.cameraPitchDeg = 54f;
        save.nightVision = false;
        save.freeOrbitCam = true;
        save.cameraSensitivity = 1.45f;
        assertTrue(save.equipped.size() == 8, "Expected all 8 gear slots populated");
        Random rng = new Random(77);
        for (int i = 0; i < 40; i++) {
            GearItem gi = GearGenerator.generatePvpArenaWeaponDrop(rng, 1 + i % 6);
            assertTrue(gi.slot == GearSlot.WEAPON || gi.slot == GearSlot.SHIELD, "Arena drop must be weapon/shield");
        }
        String serialized = save.serialize();
        SaveData restored = SaveData.deserialize(serialized);
        assertTrue(restored.equipped.size() == 8, "SaveData roundtrip lost gear");
        assertTrue(restored.hybridRune == RaceType.MAGE, "SaveData roundtrip lost hybrid rune");
        assertTrue(restored.equippedPet == PetType.FROST_WISP, "SaveData roundtrip lost pet");
        assertTrue(restored.equipped.get(GearSlot.WEAPON).enchant == EnchantType.HELLFIRE, "SaveData roundtrip lost enchant");
        assertTrue(
            !restored.realTimeShadows && restored.dynamicLights
            && !restored.nightVision && restored.freeOrbitCam
            && Math.abs(restored.cameraSensitivity - 1.45f) < 0.01f
            && Math.abs(restored.cameraPitchDeg - 54f) < 0.01f,
            "SaveData 3D settings lost"
        );

        // 2b. Verify Boosted Enemy & Boss Health
        GameEntities.EnemyEntity slime = new GameEntities.EnemyEntity(GameEntities.EnemyKind.FROST_SLIME, "TestSlime", 0f, 0f, 1.0f, false);
        GameEntities.EnemyEntity boss = new GameEntities.EnemyEntity(GameEntities.EnemyKind.BOSS, "TestBoss", 0f, 0f, 1.0f, true);
        assertTrue(slime.maxHp >= 300f, "Expected boosted enemy HP >= 300, got " + slime.maxHp);
        assertTrue(boss.maxHp >= 2000f, "Expected boosted boss HP >= 2000, got " + boss.maxHp);

        // 3. Verify 12 Story Levels & Dungeon Connectivity
        assertTrue(StoryCampaignData.getLevelCount() == 12, "Expected 12 story levels");
        for (int lvl = 1; lvl <= 12; lvl++) {
            StoryCampaignData.LevelConfig cfg = StoryCampaignData.getLevel(lvl);
            assertTrue(cfg.levelNumber == lvl, "Level mismatch");
            DungeonMap dm = new DungeonMap(lvl, 100L + lvl);
            assertTrue(dm.startRoom != null && dm.bossRoom != null, "Missing start/boss room at level " + lvl);
            assertTrue(!dm.isSolidWorld(dm.startRoom.centerWorldX(), dm.startRoom.centerWorldY()), "Start center blocked");
            assertTrue(!dm.isSolidWorld(dm.bossRoom.centerWorldX(), dm.bossRoom.centerWorldY()), "Boss center blocked");
        }

        // 4. Verify Live TCP Multiplayer ArenaServer
        int testPort = 17877;
        ArenaServer server = new ArenaServer(testPort, true);
        server.startInBackground();
        Thread.sleep(250);

        try (Socket s1 = new Socket("127.0.0.1", testPort);
             Socket s2 = new Socket("127.0.0.1", testPort)) {
            s1.setSoTimeout(3000);
            s2.setSoTimeout(3000);
            OutputStream o1 = s1.getOutputStream();
            OutputStream o2 = s2.getOutputStream();
            BufferedReader i1 = new BufferedReader(new InputStreamReader(s1.getInputStream(), StandardCharsets.UTF_8));
            BufferedReader i2 = new BufferedReader(new InputStreamReader(s2.getInputStream(), StandardCharsets.UTF_8));

            o1.write((Protocol.C_JOIN + "|Alice|" + RaceType.SHARK.ordinal() + "|-1|100\n").getBytes(StandardCharsets.UTF_8));
            o2.write((Protocol.C_JOIN + "|Bob|" + RaceType.ANGEL.ordinal() + "|" + RaceType.MAGE.ordinal() + "|120\n").getBytes(StandardCharsets.UTF_8));
            o1.flush();
            o2.flush();

            boolean gotWelcome1 = false, gotPlayer1 = false, gotTimer1 = false;
            long deadline = System.currentTimeMillis() + 2500;
            while (System.currentTimeMillis() < deadline && !(gotWelcome1 && gotPlayer1 && gotTimer1)) {
                String line = i1.readLine();
                if (line == null) break;
                if (line.startsWith(Protocol.S_WELCOME + "|")) gotWelcome1 = true;
                if (line.startsWith(Protocol.S_PLAYER + "|")) gotPlayer1 = true;
                if (line.startsWith(Protocol.S_DROP_TIMER + "|")) gotTimer1 = true;
            }
            assertTrue(gotWelcome1 && gotPlayer1 && gotTimer1, "Client 1 did not receive WELCOME + PLAYER + DTIMER");

            boolean gotWelcome2 = false;
            deadline = System.currentTimeMillis() + 2500;
            while (System.currentTimeMillis() < deadline && !gotWelcome2) {
                String line2 = i2.readLine();
                if (line2 == null) break;
                if (line2.startsWith(Protocol.S_WELCOME + "|")) gotWelcome2 = true;
            }
            assertTrue(gotWelcome2, "Client 2 welcome failed");

            // Send combat attack & ping
            o1.write((Protocol.C_ATTACK + "|0.0|0|" + ElementType.FIRE_MELEE.ordinal() + "|90|25\n").getBytes(StandardCharsets.UTF_8));
            o1.write((Protocol.C_PING + "|123456\n").getBytes(StandardCharsets.UTF_8));
            o1.flush();

            boolean gotFx = false, gotPong = false;
            deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline && !(gotFx && gotPong)) {
                String line = i1.readLine();
                if (line == null) break;
                if (line.startsWith(Protocol.S_FX + "|")) gotFx = true;
                if (line.startsWith(Protocol.S_PONG + "|123456")) gotPong = true;
            }
            assertTrue(gotFx && gotPong, "Server failed FX or PONG broadcast");
        } finally {
            server.stop();
        }

        // 5. Verify libGDX Skin Drawable registration semantics (caught panel-dark bug)
        Skin testSkin = new Skin();
        NinePatchDrawable npd = new NinePatchDrawable();
        testSkin.add("panel-dark", npd, Drawable.class);
        testSkin.add("panel-frost", npd, Drawable.class);
        assertTrue(testSkin.getDrawable("panel-dark") != null, "Skin getDrawable(panel-dark) failed");
        assertTrue(testSkin.getDrawable("panel-frost") != null, "Skin getDrawable(panel-frost) failed");

        // 6. Verify all .f3d 3D models, vertex bounds, texture links, and 1440p fonts/backdrops/portraits
        File assetsDir = new File("android/assets");
        if (assetsDir.isDirectory()) {
            Path modelsRoot = Paths.get("android/assets/models");
            List<Path> f3ds = Files.walk(modelsRoot)
                .filter(p -> p.toString().endsWith(".f3d"))
                .collect(Collectors.toList());
            assertTrue(f3ds.size() >= 60, "Expected >= 60 sculpted .f3d 3D models, found " + f3ds.size());
            for (Path p : f3ds) {
                byte[] data = Files.readAllBytes(p);
                F3dModelLoader.ParsedModel pm = F3dModelLoader.parseBytes(p.getFileName().toString(), data);
                assertTrue(pm.data.meshes.size > 0, "Empty meshes in " + p);
                assertTrue(pm.data.nodes.size > 0, "Empty nodes in " + p);
                for (ModelMesh mm : pm.data.meshes) {
                    int vCount = mm.vertices.length / 12;
                    assertTrue(vCount > 0 && vCount <= 22000, "Bad vertex count " + vCount + " in " + p);
                    short[] idx = mm.parts[0].indices;
                    for (short s : idx) {
                        int u = s & 0xFFFF;
                        assertTrue(u < vCount, "Index out of bounds in " + p);
                    }
                }
                for (F3dModelLoader.MatTexSpec sp : pm.texSpecs) {
                    if (!sp.diffusePath.isEmpty()) assertTrue(new File(assetsDir, sp.diffusePath).isFile(), "Missing diffuse " + sp.diffusePath);
                    if (!sp.specularPath.isEmpty()) assertTrue(new File(assetsDir, sp.specularPath).isFile(), "Missing spec " + sp.specularPath);
                    if (!sp.emissivePath.isEmpty()) assertTrue(new File(assetsDir, sp.emissivePath).isFile(), "Missing emis " + sp.emissivePath);
                }
            }
            for (String fn : new String[]{"ui_small.fnt", "ui_small.png", "ui_med.fnt", "ui_med.png", "ui_large.fnt", "ui_large.png"}) {
                assertTrue(new File("android/assets/fonts/" + fn).isFile(), "Missing font " + fn);
            }
            for (int i = 0; i < 10; i++) {
                assertTrue(new File("android/assets/backdrops/bg_" + i + ".png").isFile(), "Missing backdrop " + i);
            }
            for (int r = 0; r < 6; r++) {
                assertTrue(new File("android/assets/portraits/race_" + r + ".png").isFile(), "Missing race portrait " + r);
                assertTrue(new File("android/assets/portraits/pet_" + r + ".png").isFile(), "Missing pet portrait " + r);
            }
            for (int b = 0; b < 12; b++) {
                assertTrue(new File("android/assets/portraits/boss_" + b + ".png").isFile(), "Missing boss portrait " + b);
            }
            for (int i = 0; i < 6; i++) {
                assertTrue(new File("android/assets/textures/env/sky_" + i + ".png").isFile(), "Missing sky dome tex " + i);
            }
            for (String v3d : new String[]{"models/env/skydome.f3d", "models/vfx/slash_crescent.f3d", "models/vfx/vortex_spiral.f3d", "models/vfx/ice_eruption.f3d", "models/vfx/fire_pillar.f3d", "models/vfx/dome_burst.f3d", "models/vfx/meteor_core.f3d", "models/vfx/sanguine_claw.f3d", "models/vfx/sanguine_tendril.f3d", "models/vfx/ring_shockwave.f3d"}) {
                assertTrue(new File("android/assets/" + v3d).isFile(), "Missing 3D SkyDome/VFX mesh: " + v3d);
            }
            System.out.println("Verified " + f3ds.size() + " 3D .f3d models + SkyDome + 9 3D VFX meshes + PBR maps + fonts/backdrops!");
        }

        System.out.println("ALL VERIFICATION CHECKS PASSED!");
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("ASSERT FAILED: " + msg);
    }
}
