// gen_ender_dragon.py 자동 생성
package com.mayhem.client.raid;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

final class EnderDragonGeometry {
    static final java.util.Map<String, Integer> STAGES = java.util.Map.ofEntries(
        java.util.Map.entry("body/breast", 1),
        java.util.Map.entry("body/split", 6),
        java.util.Map.entry("body/neck/gorget", 1),
        java.util.Map.entry("body/neck/torn", 6),
        java.util.Map.entry("body/neck/collar", 1),
        java.util.Map.entry("body/neck2", 6),
        java.util.Map.entry("body/neck2/torn2", 6));

    static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(119, 0).addBox(-10F, -16.5F, -20.5F, 20F, 23F, 25F)
                .texOffs(146, 50).addBox(-8F, -15.5F, 2.5F, 16F, 17F, 17F)
                .texOffs(64, 86).addBox(-8.5F, -15.5F, 14F, 17F, 17F, 12F)
                .texOffs(64, 50).addBox(-7.5F, 0F, -18F, 15F, 10F, 26F),
                PartPose.offsetAndRotation(0F, -12F, 0F, 0F, 0F, 0F));
        PartDefinition breast = body.addOrReplaceChild("breast", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0F, 0F, -19F, 0F, 0F, 0F));
        PartDefinition mount_4 = breast.addOrReplaceChild("mount_4", CubeListBuilder.create()
                .texOffs(346, 67).addBox(-8.5F, -10.5F, -5F, 17F, 21F, 10F),
                PartPose.offsetAndRotation(0F, 2F, 0F, -0.2443461F, 0F, 0F));
        PartDefinition split = body.addOrReplaceChild("split", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6.5F, -9.5F, -8F, 13F, 27F, 10F),
                PartPose.offsetAndRotation(0F, -2F, -20F, 0F, 0F, 0F));
        PartDefinition mount_6 = split.addOrReplaceChild("mount_6", CubeListBuilder.create()
                .texOffs(0, 126).addBox(-2.5F, -10.5F, -3F, 5F, 21F, 6F),
                PartPose.offsetAndRotation(0F, 8F, -10F, -0.17453293F, 0F, -0.15707963F));
        PartDefinition mount_7 = split.addOrReplaceChild("mount_7", CubeListBuilder.create()
                .texOffs(492, 154).addBox(-1.5F, -5.5F, -2F, 3F, 11F, 4F),
                PartPose.offsetAndRotation(-4.2F, 10F, -10.3F, 0.10471976F, 0F, -0.31415927F));
        PartDefinition mount_8 = split.addOrReplaceChild("mount_8", CubeListBuilder.create()
                .texOffs(313, 103).addBox(-1.5F, -12F, -3F, 3F, 24F, 6F),
                PartPose.offsetAndRotation(-7.5F, 5F, -7F, 0F, 0F, -0.33161256F));
        PartDefinition mount_9 = body.addOrReplaceChild("mount_9", CubeListBuilder.create()
                .texOffs(423, 120).addBox(-4.5F, -5.5F, -7F, 9F, 11F, 14F),
                PartPose.offsetAndRotation(-12F, -11F, -13F, 0.17453293F, 0F, -0.2443461F));
        PartDefinition mount_10 = body.addOrReplaceChild("mount_10", CubeListBuilder.create()
                .texOffs(32, 196).addBox(-5.5F, -3F, -8F, 11F, 6F, 16F),
                PartPose.offsetAndRotation(-12.6F, -14.5F, -13F, 0.20943951F, 0F, -0.33161256F));
        PartDefinition mount_11 = body.addOrReplaceChild("mount_11", CubeListBuilder.create()
                .texOffs(178, 234).addBox(-2.5F, -3.5F, -6F, 5F, 7F, 12F),
                PartPose.offsetAndRotation(-10.6F, -18F, -14F, 0.43633231F, 0F, -0.17453293F));
        PartDefinition mount_12 = body.addOrReplaceChild("mount_12", CubeListBuilder.create()
                .texOffs(144, 50).addBox(-2F, -6F, -2.5F, 4F, 12F, 5F),
                PartPose.offsetAndRotation(-6F, -23F, -5F, -0.17453293F, 0F, -0.20943951F));
        PartDefinition mount_13 = split.addOrReplaceChild("mount_13", CubeListBuilder.create()
                .texOffs(492, 154).addBox(-1.5F, -5.5F, -2F, 3F, 11F, 4F),
                PartPose.offsetAndRotation(4.2F, 10F, -10.3F, 0.10471976F, 0F, 0.31415927F));
        PartDefinition mount_14 = split.addOrReplaceChild("mount_14", CubeListBuilder.create()
                .texOffs(313, 103).addBox(-1.5F, -12F, -3F, 3F, 24F, 6F),
                PartPose.offsetAndRotation(7.5F, 5F, -7F, 0F, 0F, 0.33161256F));
        PartDefinition mount_15 = body.addOrReplaceChild("mount_15", CubeListBuilder.create()
                .texOffs(423, 120).addBox(-4.5F, -5.5F, -7F, 9F, 11F, 14F),
                PartPose.offsetAndRotation(12F, -11F, -13F, 0.17453293F, 0F, 0.2443461F));
        PartDefinition mount_16 = body.addOrReplaceChild("mount_16", CubeListBuilder.create()
                .texOffs(32, 196).addBox(-5.5F, -3F, -8F, 11F, 6F, 16F),
                PartPose.offsetAndRotation(12.6F, -14.5F, -13F, 0.20943951F, 0F, 0.33161256F));
        PartDefinition mount_17 = body.addOrReplaceChild("mount_17", CubeListBuilder.create()
                .texOffs(178, 234).addBox(-2.5F, -3.5F, -6F, 5F, 7F, 12F),
                PartPose.offsetAndRotation(10.6F, -18F, -14F, 0.43633231F, 0F, 0.17453293F));
        PartDefinition mount_18 = body.addOrReplaceChild("mount_18", CubeListBuilder.create()
                .texOffs(144, 50).addBox(-2F, -6F, -2.5F, 4F, 12F, 5F),
                PartPose.offsetAndRotation(6F, -23F, -5F, -0.17453293F, 0F, 0.20943951F));
        PartDefinition mount_19 = body.addOrReplaceChild("mount_19", CubeListBuilder.create()
                .texOffs(445, 184).addBox(-8.5F, -3.5F, -6F, 17F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -16F, -16F, 0.15707963F, 0F, 0F));
        PartDefinition mount_20 = body.addOrReplaceChild("mount_20", CubeListBuilder.create()
                .texOffs(120, 50).addBox(-3F, -6.5F, -3F, 6F, 13F, 6F),
                PartPose.offsetAndRotation(0F, -22.5F, -16F, -0.17453293F, 0F, 0F));
        PartDefinition mount_21 = body.addOrReplaceChild("mount_21", CubeListBuilder.create()
                .texOffs(108, 157).addBox(-9F, -3.5F, -6F, 18F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -18F, -6F, 0.15707963F, 0F, 0F));
        PartDefinition mount_22 = body.addOrReplaceChild("mount_22", CubeListBuilder.create()
                .texOffs(0, 50).addBox(-3F, -11F, -3F, 6F, 22F, 6F),
                PartPose.offsetAndRotation(0F, -29F, -6F, -0.17453293F, 0F, 0F));
        PartDefinition mount_23 = body.addOrReplaceChild("mount_23", CubeListBuilder.create()
                .texOffs(319, 187).addBox(-8.5F, -3.5F, -6F, 17F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -17F, 5F, 0.15707963F, 0F, 0F));
        PartDefinition mount_24 = body.addOrReplaceChild("mount_24", CubeListBuilder.create()
                .texOffs(184, 0).addBox(-3F, -7.5F, -3F, 6F, 15F, 6F),
                PartPose.offsetAndRotation(0F, -24.5F, 5F, -0.17453293F, 0F, 0F));
        PartDefinition mount_25 = body.addOrReplaceChild("mount_25", CubeListBuilder.create()
                .texOffs(377, 188).addBox(-7.5F, -3.5F, -6F, 15F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -15F, 15F, 0.15707963F, 0F, 0F));
        PartDefinition mount_26 = body.addOrReplaceChild("mount_26", CubeListBuilder.create()
                .texOffs(260, 50).addBox(-3F, -6F, -3F, 6F, 12F, 6F),
                PartPose.offsetAndRotation(0F, -21F, 15F, -0.17453293F, 0F, 0F));
        PartDefinition mount_27 = body.addOrReplaceChild("mount_27", CubeListBuilder.create()
                .texOffs(134, 204).addBox(-6.5F, -3.5F, -6F, 13F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -11F, 24F, 0.15707963F, 0F, 0F));
        PartDefinition mount_28 = body.addOrReplaceChild("mount_28", CubeListBuilder.create()
                .texOffs(122, 86).addBox(-3F, -4.5F, -3F, 6F, 9F, 6F),
                PartPose.offsetAndRotation(0F, -15.5F, 24F, -0.17453293F, 0F, 0F));
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(212, 50).addBox(-5.5F, -6.5F, -31F, 11F, 13F, 26F)
                .texOffs(152, 161).addBox(-2.4F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(71, 220).addBox(-6.5F, -8.3F, -21F, 13F, 5F, 10F)
                .texOffs(287, 29).addBox(-6F, -7.6F, -29.5F, 12F, 4F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.31415927F, 0F, 0F));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(127, 84).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(431, 154).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(255, 184).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(134, 232).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(378, 29).addBox(-5F, -2F, -24F, 10F, 4F, 8F)
                .texOffs(401, 216).addBox(-4.5F, 7.1F, -27F, 9F, 2F, 18F)
                .texOffs(320, 29).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F)
                .texOffs(320, 29).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.31415927F, 0F, 0F));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(263, 103).addBox(-5F, 0.4F, -28F, 10F, 4F, 30F)
                .texOffs(28, 168).addBox(-4.5F, -0.6F, -27F, 9F, 2F, 26F)
                .texOffs(195, 50).addBox(-4.5F, -5F, -7.5F, 9F, 7F, 9F)
                .texOffs(80, 144).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(53, 240).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(320, 29).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F)
                .texOffs(80, 144).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(53, 240).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(320, 29).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition gorget = neck.addOrReplaceChild("gorget", CubeListBuilder.create()
                .texOffs(379, 120).addBox(-4.5F, -5F, -12F, 9F, 8F, 26F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition torn = neck.addOrReplaceChild("torn", CubeListBuilder.create()
                .texOffs(118, 176).addBox(-0.4F, -4.5F, -11.5F, 6F, 7F, 21F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition collar = neck.addOrReplaceChild("collar", CubeListBuilder.create()
                .texOffs(237, 96).addBox(-7.5F, -8F, -6.5F, 15F, 16F, 13F),
                PartPose.offsetAndRotation(0F, 0F, -5F, 0F, 0F, 0F));
        PartDefinition mount_34 = collar.addOrReplaceChild("mount_34", CubeListBuilder.create()
                .texOffs(0, 101).addBox(-2.5F, -5.5F, -2.5F, 5F, 11F, 5F),
                PartPose.offsetAndRotation(0F, -12F, -2F, 0.52359878F, 0F, 0F));
        PartDefinition mount_37 = neck.addOrReplaceChild("mount_37", CubeListBuilder.create()
                .texOffs(36, 0).addBox(-1.5F, -3.5F, -1.5F, 3F, 7F, 3F),
                PartPose.offsetAndRotation(0F, -9F, -25F, 0.61086524F, 0F, 0F));
        PartDefinition mount_38 = neck.addOrReplaceChild("mount_38", CubeListBuilder.create()
                .texOffs(496, 0).addBox(-2F, -4.5F, -2F, 4F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition mount_41 = head.addOrReplaceChild("mount_41", CubeListBuilder.create()
                .texOffs(375, 154).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_49 = head.addOrReplaceChild("mount_49", CubeListBuilder.create()
                .texOffs(439, 220).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_50 = head.addOrReplaceChild("mount_50", CubeListBuilder.create()
                .texOffs(236, 234).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_55 = head.addOrReplaceChild("mount_55", CubeListBuilder.create()
                .texOffs(439, 220).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_56 = head.addOrReplaceChild("mount_56", CubeListBuilder.create()
                .texOffs(236, 234).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition neck2 = body.addOrReplaceChild("neck2", CubeListBuilder.create()
                .texOffs(212, 50).addBox(-5.5F, -6.5F, -31F, 11F, 13F, 26F)
                .texOffs(152, 161).addBox(-6.6F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(71, 220).addBox(-6.5F, -8.3F, -21F, 13F, 5F, 10F)
                .texOffs(287, 29).addBox(-6F, -7.6F, -29.5F, 12F, 4F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.31415927F, 0F, 0F));
        PartDefinition head2 = neck2.addOrReplaceChild("head2", CubeListBuilder.create()
                .texOffs(127, 84).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(246, 167).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(255, 184).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(134, 232).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(378, 29).addBox(-5F, -2F, -24F, 10F, 4F, 8F)
                .texOffs(401, 216).addBox(-4.5F, 7.1F, -27F, 9F, 2F, 18F)
                .texOffs(320, 29).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F)
                .texOffs(320, 29).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.31415927F, 0F, 0F));
        PartDefinition jaw2 = head2.addOrReplaceChild("jaw2", CubeListBuilder.create()
                .texOffs(263, 103).addBox(-5F, 0.4F, -28F, 10F, 4F, 30F)
                .texOffs(28, 168).addBox(-4.5F, -0.6F, -27F, 9F, 2F, 26F)
                .texOffs(195, 50).addBox(-4.5F, -5F, -7.5F, 9F, 7F, 9F)
                .texOffs(80, 144).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(53, 240).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(320, 29).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F)
                .texOffs(80, 144).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(53, 240).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(320, 29).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition torn2 = neck2.addOrReplaceChild("torn2", CubeListBuilder.create()
                .texOffs(118, 176).addBox(-5.6F, -4.5F, -11.5F, 6F, 7F, 21F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition mount_66 = neck2.addOrReplaceChild("mount_66", CubeListBuilder.create()
                .texOffs(496, 0).addBox(-2F, -4.5F, -2F, 4F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition mount_69 = head2.addOrReplaceChild("mount_69", CubeListBuilder.create()
                .texOffs(375, 154).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_77 = head2.addOrReplaceChild("mount_77", CubeListBuilder.create()
                .texOffs(439, 220).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_78 = head2.addOrReplaceChild("mount_78", CubeListBuilder.create()
                .texOffs(236, 234).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_83 = head2.addOrReplaceChild("mount_83", CubeListBuilder.create()
                .texOffs(414, 236).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(-9F, -4F, -10F, 0.62831853F, -0.29670597F, 0F));
        PartDefinition mount_84 = head2.addOrReplaceChild("mount_84", CubeListBuilder.create()
                .texOffs(132, 127).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(-11F, -9F, -1F, -0.13962634F, 0.13962634F, 0F));
        PartDefinition mount_85 = head2.addOrReplaceChild("mount_85", CubeListBuilder.create()
                .texOffs(365, 187).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(-9F, -10F, 6F, 0.45378561F, 0.48869219F, 0F));
        PartDefinition mount_86 = head2.addOrReplaceChild("mount_86", CubeListBuilder.create()
                .texOffs(439, 220).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_87 = head2.addOrReplaceChild("mount_87", CubeListBuilder.create()
                .texOffs(236, 234).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition mount_92 = head2.addOrReplaceChild("mount_92", CubeListBuilder.create()
                .texOffs(414, 236).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(9F, -4F, -10F, 0.62831853F, 0.29670597F, 0F));
        PartDefinition mount_93 = head2.addOrReplaceChild("mount_93", CubeListBuilder.create()
                .texOffs(132, 127).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(11F, -9F, -1F, -0.13962634F, -0.13962634F, 0F));
        PartDefinition mount_94 = head2.addOrReplaceChild("mount_94", CubeListBuilder.create()
                .texOffs(365, 187).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(9F, -10F, 6F, 0.45378561F, -0.48869219F, 0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(33, 50).addBox(-6.5F, -6.5F, -2F, 13F, 13F, 12F)
                .texOffs(412, 67).addBox(-6F, -6F, 6F, 12F, 12F, 11F),
                PartPose.offsetAndRotation(0F, -8F, 22F, -0.34906585F, 0F, 0F));
        PartDefinition mount_97 = tail.addOrReplaceChild("mount_97", CubeListBuilder.create()
                .texOffs(26, 37).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -6.5F, 4F, -0.27925268F, 0F, 0F));
        PartDefinition tail2 = tail.addOrReplaceChild("tail2", CubeListBuilder.create()
                .texOffs(172, 189).addBox(-5.5F, -5.5F, -2F, 11F, 11F, 12F)
                .texOffs(80, 115).addBox(-5F, -5F, 6F, 10F, 10F, 11F),
                PartPose.offsetAndRotation(0F, 0F, 15F, -0.06981317F, 0F, 0F));
        PartDefinition mount_100 = tail2.addOrReplaceChild("mount_100", CubeListBuilder.create()
                .texOffs(492, 79).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -5.5F, 4F, -0.27925268F, 0F, 0F));
        PartDefinition tail3 = tail2.addOrReplaceChild("tail3", CubeListBuilder.create()
                .texOffs(467, 203).addBox(-5F, -5F, -2F, 10F, 10F, 12F)
                .texOffs(0, 216).addBox(-4.5F, -4.5F, 6F, 9F, 9F, 11F),
                PartPose.offsetAndRotation(0F, 0F, 15F, 0.10471976F, 0F, 0F));
        PartDefinition mount_103 = tail3.addOrReplaceChild("mount_103", CubeListBuilder.create()
                .texOffs(353, 103).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -5F, 4F, -0.27925268F, 0F, 0F));
        PartDefinition tail4 = tail3.addOrReplaceChild("tail4", CubeListBuilder.create()
                .texOffs(272, 206).addBox(-4.5F, -4.5F, -2F, 9F, 9F, 12F)
                .texOffs(211, 89).addBox(-4F, -4F, 6F, 8F, 8F, 11F),
                PartPose.offsetAndRotation(0F, 0F, 15F, 0.15707963F, 0F, 0F));
        PartDefinition mount_106 = tail4.addOrReplaceChild("mount_106", CubeListBuilder.create()
                .texOffs(290, 167).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -4.5F, 4F, -0.27925268F, 0F, 0F));
        PartDefinition tail_tip = tail4.addOrReplaceChild("tail_tip", CubeListBuilder.create()
                .texOffs(105, 223).addBox(-4F, -4F, -2F, 8F, 8F, 12F)
                .texOffs(469, 29).addBox(-5F, -5F, 6.5F, 10F, 10F, 5F)
                .texOffs(321, 150).addBox(-5.5F, -5.5F, 9.5F, 11F, 11F, 11F)
                .texOffs(186, 161).addBox(-9.5F, -3F, 11.8F, 19F, 6F, 6F)
                .texOffs(119, 0).addBox(-3F, -9.5F, 12F, 6F, 19F, 6F)
                .texOffs(132, 114).addBox(-3.5F, -3.5F, 17F, 7F, 7F, 6F),
                PartPose.offsetAndRotation(0F, 0F, 15F, 0.10471976F, 0F, 0F));
        PartDefinition mount_108 = tail_tip.addOrReplaceChild("mount_108", CubeListBuilder.create()
                .texOffs(491, 184).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -4F, 4F, -0.27925268F, 0F, 0F));
        PartDefinition seam_head = head.addOrReplaceChild("seam_head", CubeListBuilder.create()
                .texOffs(351, 150).addBox(-0.5F, -7.7F, 11F, 1F, 15F, 22F)
                .texOffs(40, 126).addBox(-0.5F, -4.3F, -0.5F, 1F, 11F, 14F),
                PartPose.offsetAndRotation(0F, 2F, -30F, 0F, 0F, 0F));
        PartDefinition seam_jaw = jaw.addOrReplaceChild("seam_jaw", CubeListBuilder.create()
                .texOffs(75, 153).addBox(-0.5F, -2.6F, 0F, 1F, 6F, 31F),
                PartPose.offsetAndRotation(0F, 2F, -29F, 0F, 0F, 0F));
        PartDefinition seam_neck = neck.addOrReplaceChild("seam_neck", CubeListBuilder.create()
                .texOffs(0, 50).addBox(-0.5F, -9.4F, 0F, 1F, 20F, 31F),
                PartPose.offsetAndRotation(0F, 0F, -31F, 0F, 0F, 0F));
        PartDefinition half_l = body.addOrReplaceChild("half_l", CubeListBuilder.create()
                .texOffs(374, 77).addBox(-0.5F, -6.5F, -31F, 6F, 13F, 26F)
                .texOffs(449, 120).addBox(-0.5F, 2F, -31F, 5F, 8F, 26F)
                .texOffs(287, 0).addBox(-0.5F, -8F, -11.5F, 8F, 16F, 13F)
                .texOffs(34, 240).addBox(-0.5F, -8.3F, -21F, 7F, 5F, 10F)
                .texOffs(282, 254).addBox(0F, -7.6F, -29.5F, 6F, 4F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.31415927F, 0F, 0F));
        PartDefinition half_l_head = half_l.addOrReplaceChild("half_l_head", CubeListBuilder.create()
                .texOffs(218, 125).addBox(-0.5F, -2.5F, -16.5F, 9F, 11F, 19F)
                .texOffs(294, 79).addBox(-0.5F, 1F, -20.5F, 8F, 6F, 7F)
                .texOffs(369, 211).addBox(-0.5F, -4.5F, -20.5F, 8F, 5F, 17F)
                .texOffs(201, 242).addBox(-0.5F, 4.35F, -29.3F, 6F, 4F, 11F)
                .texOffs(0, 37).addBox(0F, -2F, -24F, 5F, 4F, 8F)
                .texOffs(340, 228).addBox(-0.5F, 7.1F, -27F, 5F, 2F, 18F)
                .texOffs(320, 29).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.31415927F, 0F, 0F));
        PartDefinition half_l_jaw = half_l_head.addOrReplaceChild("half_l_jaw", CubeListBuilder.create()
                .texOffs(128, 123).addBox(0F, 0.4F, -28F, 5F, 4F, 30F)
                .texOffs(405, 188).addBox(-0.5F, -0.6F, -27F, 5F, 2F, 26F)
                .texOffs(168, 127).addBox(-0.5F, -5F, -7.5F, 5F, 7F, 9F)
                .texOffs(80, 144).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(53, 240).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(320, 29).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition half_l_mount_34 = half_l.addOrReplaceChild("half_l_mount_34", CubeListBuilder.create()
                .texOffs(180, 84).addBox(-0.5F, -5.5F, -2.5F, 3F, 11F, 5F),
                PartPose.offsetAndRotation(0F, -12F, -7F, 0.52359878F, 0F, 0F));
        PartDefinition half_l_mount_37 = half_l.addOrReplaceChild("half_l_mount_37", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.5F, -3.5F, -1.5F, 2F, 7F, 3F),
                PartPose.offsetAndRotation(0F, -9F, -25F, 0.61086524F, 0F, 0F));
        PartDefinition half_l_mount_38 = half_l.addOrReplaceChild("half_l_mount_38", CubeListBuilder.create()
                .texOffs(287, 0).addBox(0F, -4.5F, -2F, 2F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition half_l_mount_41 = half_l_head.addOrReplaceChild("half_l_mount_41", CubeListBuilder.create()
                .texOffs(231, 217).addBox(0F, -2.5F, -4F, 8F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition half_l_mount_55 = half_l_head.addOrReplaceChild("half_l_mount_55", CubeListBuilder.create()
                .texOffs(439, 220).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition half_l_mount_56 = half_l_head.addOrReplaceChild("half_l_mount_56", CubeListBuilder.create()
                .texOffs(236, 234).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition fresh_l = half_l.addOrReplaceChild("fresh_l", CubeListBuilder.create()
                .texOffs(317, 111).addBox(-5.5F, -6.5F, -31F, 5F, 13F, 26F)
                .texOffs(397, 154).addBox(-4.5F, 2F, -31F, 4F, 8F, 26F)
                .texOffs(469, 0).addBox(-7.5F, -8F, -11.5F, 7F, 16F, 13F)
                .texOffs(440, 244).addBox(-6.5F, -8.3F, -21F, 6F, 5F, 10F)
                .texOffs(312, 254).addBox(-6F, -7.6F, -29.5F, 6F, 4F, 9F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition fresh_l_head = half_l_head.addOrReplaceChild("fresh_l_head", CubeListBuilder.create()
                .texOffs(457, 154).addBox(-8.5F, -2.5F, -16.5F, 8F, 11F, 19F)
                .texOffs(302, 184).addBox(-7.5F, 1F, -20.5F, 7F, 6F, 7F)
                .texOffs(200, 217).addBox(-7.5F, -4.5F, -20.5F, 7F, 5F, 17F)
                .texOffs(368, 253).addBox(-5.5F, 4.35F, -29.3F, 5F, 4F, 11F)
                .texOffs(466, 79).addBox(-5F, -2F, -24F, 5F, 4F, 8F)
                .texOffs(268, 234).addBox(-4.5F, 7.1F, -27F, 4F, 2F, 18F)
                .texOffs(406, 29).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition fresh_l_jaw = half_l_jaw.addOrReplaceChild("fresh_l_jaw", CubeListBuilder.create()
                .texOffs(0, 126).addBox(-5F, 0.4F, -28F, 5F, 4F, 30F)
                .texOffs(238, 206).addBox(-4.5F, -0.6F, -27F, 4F, 2F, 26F)
                .texOffs(485, 120).addBox(-4.5F, -5F, -7.5F, 4F, 7F, 9F)
                .texOffs(400, 254).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(15, 251).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(406, 29).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition fresh_l_mount_34 = fresh_l.addOrReplaceChild("fresh_l_mount_34", CubeListBuilder.create()
                .texOffs(0, 160).addBox(-2.5F, -5.5F, -2.5F, 2F, 11F, 5F),
                PartPose.offsetAndRotation(0F, -12F, -7F, 0.52359878F, 0F, 0F));
        PartDefinition fresh_l_mount_37 = fresh_l.addOrReplaceChild("fresh_l_mount_37", CubeListBuilder.create()
                .texOffs(208, 0).addBox(-1.5F, -3.5F, -1.5F, 1F, 7F, 3F),
                PartPose.offsetAndRotation(0F, -9F, -25F, 0.61086524F, 0F, 0F));
        PartDefinition fresh_l_mount_38 = fresh_l.addOrReplaceChild("fresh_l_mount_38", CubeListBuilder.create()
                .texOffs(316, 0).addBox(-2F, -4.5F, -2F, 2F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition fresh_l_mount_41 = fresh_l_head.addOrReplaceChild("fresh_l_mount_41", CubeListBuilder.create()
                .texOffs(396, 236).addBox(-8F, -2.5F, -4F, 8F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition fresh_l_mount_49 = fresh_l_head.addOrReplaceChild("fresh_l_mount_49", CubeListBuilder.create()
                .texOffs(467, 225).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition fresh_l_mount_50 = fresh_l_head.addOrReplaceChild("fresh_l_mount_50", CubeListBuilder.create()
                .texOffs(76, 235).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition half_r = body.addOrReplaceChild("half_r", CubeListBuilder.create()
                .texOffs(96, 114).addBox(-5.5F, -6.5F, -31F, 5F, 13F, 26F)
                .texOffs(212, 155).addBox(-4.5F, 2F, -31F, 4F, 8F, 26F)
                .texOffs(294, 50).addBox(-7.5F, -8F, -11.5F, 7F, 16F, 13F)
                .texOffs(472, 246).addBox(-6.5F, -8.3F, -21F, 6F, 5F, 10F)
                .texOffs(78, 255).addBox(-6F, -7.6F, -29.5F, 6F, 4F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.31415927F, 0F, 0F));
        PartDefinition half_r_head = half_r.addOrReplaceChild("half_r_head", CubeListBuilder.create()
                .texOffs(0, 160).addBox(-8.5F, -2.5F, -16.5F, 8F, 11F, 19F)
                .texOffs(70, 196).addBox(-7.5F, 1F, -20.5F, 7F, 6F, 7F)
                .texOffs(40, 218).addBox(-7.5F, -4.5F, -20.5F, 7F, 5F, 17F)
                .texOffs(224, 254).addBox(-5.5F, 4.35F, -29.3F, 5F, 4F, 11F)
                .texOffs(397, 167).addBox(-5F, -2F, -24F, 5F, 4F, 8F)
                .texOffs(312, 234).addBox(-4.5F, 7.1F, -27F, 4F, 2F, 18F)
                .texOffs(320, 29).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.31415927F, 0F, 0F));
        PartDefinition half_r_jaw = half_r_head.addOrReplaceChild("half_r_jaw", CubeListBuilder.create()
                .texOffs(168, 127).addBox(-5F, 0.4F, -28F, 5F, 4F, 30F)
                .texOffs(298, 206).addBox(-4.5F, -0.6F, -27F, 4F, 2F, 26F)
                .texOffs(256, 254).addBox(-4.5F, -5F, -7.5F, 4F, 7F, 9F)
                .texOffs(80, 144).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(53, 240).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(320, 29).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition half_r_mount_34 = half_r.addOrReplaceChild("half_r_mount_34", CubeListBuilder.create()
                .texOffs(35, 163).addBox(-2.5F, -5.5F, -2.5F, 2F, 11F, 5F),
                PartPose.offsetAndRotation(0F, -12F, -7F, 0.52359878F, 0F, 0F));
        PartDefinition half_r_mount_37 = half_r.addOrReplaceChild("half_r_mount_37", CubeListBuilder.create()
                .texOffs(208, 10).addBox(-1.5F, -3.5F, -1.5F, 1F, 7F, 3F),
                PartPose.offsetAndRotation(0F, -9F, -25F, 0.61086524F, 0F, 0F));
        PartDefinition half_r_mount_38 = half_r.addOrReplaceChild("half_r_mount_38", CubeListBuilder.create()
                .texOffs(378, 0).addBox(-2F, -4.5F, -2F, 2F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition half_r_mount_41 = half_r_head.addOrReplaceChild("half_r_mount_41", CubeListBuilder.create()
                .texOffs(142, 247).addBox(-8F, -2.5F, -4F, 8F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition half_r_mount_49 = half_r_head.addOrReplaceChild("half_r_mount_49", CubeListBuilder.create()
                .texOffs(439, 220).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition half_r_mount_50 = half_r_head.addOrReplaceChild("half_r_mount_50", CubeListBuilder.create()
                .texOffs(236, 234).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition fresh_r = half_r.addOrReplaceChild("fresh_r", CubeListBuilder.create()
                .texOffs(173, 88).addBox(-0.5F, -6.5F, -31F, 6F, 13F, 26F)
                .texOffs(44, 134).addBox(-0.5F, 2F, -31F, 5F, 8F, 26F)
                .texOffs(378, 0).addBox(-0.5F, -8F, -11.5F, 8F, 16F, 13F)
                .texOffs(108, 243).addBox(-0.5F, -8.3F, -21F, 7F, 5F, 10F)
                .texOffs(189, 257).addBox(0F, -7.6F, -29.5F, 6F, 4F, 9F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition fresh_r_head = half_r_head.addOrReplaceChild("fresh_r_head", CubeListBuilder.create()
                .texOffs(255, 137).addBox(-0.5F, -2.5F, -16.5F, 9F, 11F, 19F)
                .texOffs(0, 251).addBox(-0.5F, 1F, -20.5F, 8F, 6F, 7F)
                .texOffs(167, 212).addBox(-0.5F, -4.5F, -20.5F, 8F, 5F, 17F)
                .texOffs(345, 248).addBox(-0.5F, 4.35F, -29.3F, 6F, 4F, 11F)
                .texOffs(431, 167).addBox(0F, -2F, -24F, 5F, 4F, 8F)
                .texOffs(368, 233).addBox(-0.5F, 7.1F, -27F, 5F, 2F, 18F)
                .texOffs(406, 29).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition fresh_r_jaw = half_r_jaw.addOrReplaceChild("fresh_r_jaw", CubeListBuilder.create()
                .texOffs(281, 150).addBox(0F, 0.4F, -28F, 5F, 4F, 30F)
                .texOffs(72, 192).addBox(-0.5F, -0.6F, -27F, 5F, 2F, 26F)
                .texOffs(208, 127).addBox(-0.5F, -5F, -7.5F, 5F, 7F, 9F)
                .texOffs(400, 254).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(15, 251).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(406, 29).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition fresh_r_mount_34 = fresh_r.addOrReplaceChild("fresh_r_mount_34", CubeListBuilder.create()
                .texOffs(292, 137).addBox(-0.5F, -5.5F, -2.5F, 3F, 11F, 5F),
                PartPose.offsetAndRotation(0F, -12F, -7F, 0.52359878F, 0F, 0F));
        PartDefinition fresh_r_mount_37 = fresh_r.addOrReplaceChild("fresh_r_mount_37", CubeListBuilder.create()
                .texOffs(469, 0).addBox(-0.5F, -3.5F, -1.5F, 2F, 7F, 3F),
                PartPose.offsetAndRotation(0F, -9F, -25F, 0.61086524F, 0F, 0F));
        PartDefinition fresh_r_mount_38 = fresh_r.addOrReplaceChild("fresh_r_mount_38", CubeListBuilder.create()
                .texOffs(407, 0).addBox(0F, -4.5F, -2F, 2F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition fresh_r_mount_41 = fresh_r_head.addOrReplaceChild("fresh_r_mount_41", CubeListBuilder.create()
                .texOffs(166, 253).addBox(0F, -2.5F, -4F, 8F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition fresh_r_mount_55 = fresh_r_head.addOrReplaceChild("fresh_r_mount_55", CubeListBuilder.create()
                .texOffs(467, 225).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition fresh_r_mount_56 = fresh_r_head.addOrReplaceChild("fresh_r_mount_56", CubeListBuilder.create()
                .texOffs(76, 235).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition wing_left = body.addOrReplaceChild("wing_left", CubeListBuilder.create()
                .texOffs(346, 45).addBox(-2F, -3F, -3F, 50F, 6F, 6F)
                .texOffs(72, 168).addBox(42F, -4F, -4F, 8F, 8F, 8F)
                .texOffs(332, 206).addBox(-0.5F, -2.3F, -2F, 9F, 4F, 18F)
                .texOffs(414, 95).addBox(2.5F, -0.6F, 0.31176471F, 20F, 1F, 24F)
                .texOffs(287, 0).addBox(21.82352941F, -0.5F, 0.14705882F, 24F, 1F, 43F),
                PartPose.offsetAndRotation(11F, -19F, -8F, -1.20427718F, -0.75049158F, -0.45378561F));
        PartDefinition wing_left_tip = wing_left.addOrReplaceChild("wing_left_tip", CubeListBuilder.create()
                .texOffs(0, 0).addBox(0.29117647F, -0.65F, -0.01176471F, 35F, 1F, 49F)
                .texOffs(282, 44).addBox(-2.5F, -2.5F, -2.64705882F, 5F, 5F, 54F),
                PartPose.offsetAndRotation(46F, 0F, 0F, 0.05235988F, -0.54105207F, -0.38397244F));
        PartDefinition mount_220 = wing_left_tip.addOrReplaceChild("mount_220", CubeListBuilder.create()
                .texOffs(346, 57).addBox(-19.5F, -2.5F, -2.5F, 39F, 5F, 5F),
                PartPose.offsetAndRotation(17.58823529F, -0.2F, 6.76470588F, 0F, -0.38397244F, 0F));
        PartDefinition mount_221 = wing_left.addOrReplaceChild("mount_221", CubeListBuilder.create()
                .texOffs(412, 45).addBox(-2F, -2F, -23F, 4F, 4F, 46F),
                PartPose.offsetAndRotation(40.58823529F, 0.3F, 21.64705882F, 0F, 0.20943951F, 0F));
        PartDefinition mount_223 = wing_left_tip.addOrReplaceChild("mount_223", CubeListBuilder.create()
                .texOffs(244, 50).addBox(-2F, -2F, -21F, 4F, 4F, 42F),
                PartPose.offsetAndRotation(14.88235294F, 0F, 16.23529412F, 0F, 0.76794487F, 0F));
        PartDefinition leg_front_left = body.addOrReplaceChild("leg_front_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_left = leg_front_left.addOrReplaceChild("shin_front_left", CubeListBuilder.create()
                .texOffs(353, 116).addBox(-5F, 11F, -15.65F, 12F, 8F, 13F)
                .texOffs(455, 120).addBox(-4.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-4.4F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(-0.5F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-0.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(3.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(3.4F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(6F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_224 = leg_front_left.addOrReplaceChild("mount_224", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(3.5F, 6F, 0F, -0.27925268F, 0F, -0.33161256F));
        PartDefinition mount_225 = leg_front_left.addOrReplaceChild("mount_225", CubeListBuilder.create()
                .texOffs(218, 194).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(6F, 14F, -5F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_226 = shin_front_left.addOrReplaceChild("mount_226", CubeListBuilder.create()
                .texOffs(0, 190).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_227 = shin_front_left.addOrReplaceChild("mount_227", CubeListBuilder.create()
                .texOffs(294, 234).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_left = body.addOrReplaceChild("leg_back_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_left = leg_back_left.addOrReplaceChild("shin_back_left", CubeListBuilder.create()
                .texOffs(353, 116).addBox(-5F, 11F, -1.65F, 12F, 8F, 13F)
                .texOffs(455, 120).addBox(-4.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-4.4F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(-0.5F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-0.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(3.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(3.4F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(5F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_235 = leg_back_left.addOrReplaceChild("mount_235", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(2.5F, 6F, 0F, -0.15707963F, 0F, -0.33161256F));
        PartDefinition mount_236 = leg_back_left.addOrReplaceChild("mount_236", CubeListBuilder.create()
                .texOffs(218, 194).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(5F, 14F, -2F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_237 = leg_back_left.addOrReplaceChild("mount_237", CubeListBuilder.create()
                .texOffs(478, 95).addBox(-3F, -5F, -5F, 6F, 10F, 10F),
                PartPose.offsetAndRotation(4F, 1F, 1F, 0.52359878F, 0F, 0.41887902F));
        PartDefinition mount_238 = shin_back_left.addOrReplaceChild("mount_238", CubeListBuilder.create()
                .texOffs(0, 190).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_239 = shin_back_left.addOrReplaceChild("mount_239", CubeListBuilder.create()
                .texOffs(0, 236).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(1F, 7F, 5F, -0.34906585F, 0F, 0F));
        PartDefinition wing_right = body.addOrReplaceChild("wing_right", CubeListBuilder.create()
                .texOffs(346, 45).addBox(-48F, -3F, -3F, 50F, 6F, 6F)
                .texOffs(72, 168).addBox(-50F, -4F, -4F, 8F, 8F, 8F)
                .texOffs(332, 206).addBox(-8.5F, -2.3F, -2F, 9F, 4F, 18F)
                .texOffs(0, 101).addBox(-22.5F, -0.6F, 0.31176471F, 20F, 1F, 24F)
                .texOffs(378, 1).addBox(-45.82352941F, -0.5F, 0.14705882F, 24F, 1F, 43F),
                PartPose.offsetAndRotation(-11F, -19F, -8F, -1.20427718F, 0.75049158F, 0.45378561F));
        PartDefinition wing_right_tip = wing_right.addOrReplaceChild("wing_right_tip", CubeListBuilder.create()
                .texOffs(168, 0).addBox(-35.29117647F, -0.65F, -0.01176471F, 35F, 1F, 49F)
                .texOffs(282, 44).addBox(-2.5F, -2.5F, -2.64705882F, 5F, 5F, 54F),
                PartPose.offsetAndRotation(-46F, 0F, 0F, 0.05235988F, 0.54105207F, 0.38397244F));
        PartDefinition mount_253 = wing_right_tip.addOrReplaceChild("mount_253", CubeListBuilder.create()
                .texOffs(346, 57).addBox(-19.5F, -2.5F, -2.5F, 39F, 5F, 5F),
                PartPose.offsetAndRotation(-17.58823529F, -0.2F, 6.76470588F, 0F, 0.38397244F, 0F));
        PartDefinition mount_254 = wing_right.addOrReplaceChild("mount_254", CubeListBuilder.create()
                .texOffs(412, 45).addBox(-2F, -2F, -23F, 4F, 4F, 46F),
                PartPose.offsetAndRotation(-40.58823529F, 0.3F, 21.64705882F, 0F, -0.20943951F, 0F));
        PartDefinition mount_256 = wing_right_tip.addOrReplaceChild("mount_256", CubeListBuilder.create()
                .texOffs(244, 50).addBox(-2F, -2F, -21F, 4F, 4F, 42F),
                PartPose.offsetAndRotation(-14.88235294F, 0F, 16.23529412F, 0F, -0.76794487F, 0F));
        PartDefinition leg_front_right = body.addOrReplaceChild("leg_front_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_right = leg_front_right.addOrReplaceChild("shin_front_right", CubeListBuilder.create()
                .texOffs(353, 116).addBox(-7F, 11F, -15.65F, 12F, 8F, 13F)
                .texOffs(455, 120).addBox(-6.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-6.4F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(-2.5F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-2.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(1.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(1.4F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-6F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_257 = leg_front_right.addOrReplaceChild("mount_257", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(-3.5F, 6F, 0F, -0.27925268F, 0F, 0.33161256F));
        PartDefinition mount_258 = leg_front_right.addOrReplaceChild("mount_258", CubeListBuilder.create()
                .texOffs(218, 194).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(-6F, 14F, -5F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_259 = shin_front_right.addOrReplaceChild("mount_259", CubeListBuilder.create()
                .texOffs(0, 190).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_260 = shin_front_right.addOrReplaceChild("mount_260", CubeListBuilder.create()
                .texOffs(294, 234).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_right = body.addOrReplaceChild("leg_back_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_right = leg_back_right.addOrReplaceChild("shin_back_right", CubeListBuilder.create()
                .texOffs(353, 116).addBox(-7F, 11F, -1.65F, 12F, 8F, 13F)
                .texOffs(455, 120).addBox(-6.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-6.4F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(-2.5F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(-2.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(455, 120).addBox(1.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(206, 189).addBox(1.4F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-5F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_268 = leg_back_right.addOrReplaceChild("mount_268", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(-2.5F, 6F, 0F, -0.15707963F, 0F, 0.33161256F));
        PartDefinition mount_269 = leg_back_right.addOrReplaceChild("mount_269", CubeListBuilder.create()
                .texOffs(218, 194).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(-5F, 14F, -2F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_270 = leg_back_right.addOrReplaceChild("mount_270", CubeListBuilder.create()
                .texOffs(478, 95).addBox(-3F, -5F, -5F, 6F, 10F, 10F),
                PartPose.offsetAndRotation(-4F, 1F, 1F, 0.52359878F, 0F, -0.41887902F));
        PartDefinition mount_271 = shin_back_right.addOrReplaceChild("mount_271", CubeListBuilder.create()
                .texOffs(0, 190).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_272 = shin_back_right.addOrReplaceChild("mount_272", CubeListBuilder.create()
                .texOffs(0, 236).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, 5F, -0.34906585F, 0F, 0F));
        return LayerDefinition.create(mesh, 512, 512);
    }
}
