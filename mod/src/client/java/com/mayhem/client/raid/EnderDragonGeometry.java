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
                .texOffs(0, 0).addBox(-13F, -16F, -20.5F, 26F, 26F, 41F)
                .texOffs(225, 37).addBox(-11F, -14F, 8.5F, 22F, 20F, 17F)
                .texOffs(134, 0).addBox(-10F, 0F, -17F, 20F, 20F, 34F),
                PartPose.offsetAndRotation(0F, -12F, 0F, 0F, 0F, 0F));
        PartDefinition breast = body.addOrReplaceChild("breast", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0F, 0F, -19F, 0F, 0F, 0F));
        PartDefinition mount_3 = breast.addOrReplaceChild("mount_3", CubeListBuilder.create()
                .texOffs(330, 0).addBox(-10.5F, -12.5F, -5F, 21F, 25F, 10F),
                PartPose.offsetAndRotation(0F, 5F, 0F, -0.2443461F, 0F, 0F));
        PartDefinition split = body.addOrReplaceChild("split", CubeListBuilder.create()
                .texOffs(303, 37).addBox(-8F, -10F, -9.5F, 16F, 32F, 11F),
                PartPose.offsetAndRotation(0F, -2F, -20F, 0F, 0F, 0F));
        PartDefinition mount_5 = split.addOrReplaceChild("mount_5", CubeListBuilder.create()
                .texOffs(357, 37).addBox(-2.5F, -10.5F, -3F, 5F, 21F, 6F),
                PartPose.offsetAndRotation(0F, 11F, -12F, -0.17453293F, 0F, -0.15707963F));
        PartDefinition mount_6 = split.addOrReplaceChild("mount_6", CubeListBuilder.create()
                .texOffs(286, 37).addBox(-1.5F, -5.5F, -2F, 3F, 11F, 4F),
                PartPose.offsetAndRotation(-4.6F, 13F, -12.3F, 0.10471976F, 0F, -0.31415927F));
        PartDefinition mount_7 = split.addOrReplaceChild("mount_7", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2F, -14.5F, -3F, 4F, 29F, 6F),
                PartPose.offsetAndRotation(-9F, 8F, -8F, 0F, 0F, -0.33161256F));
        PartDefinition mount_8 = body.addOrReplaceChild("mount_8", CubeListBuilder.create()
                .texOffs(442, 94).addBox(-6F, -6F, -8F, 12F, 12F, 16F),
                PartPose.offsetAndRotation(-15F, -10F, -14F, 0.17453293F, 0F, -0.2443461F));
        PartDefinition mount_9 = body.addOrReplaceChild("mount_9", CubeListBuilder.create()
                .texOffs(178, 98).addBox(-7F, -3.5F, -9F, 14F, 7F, 18F),
                PartPose.offsetAndRotation(-16F, -14F, -14F, 0.20943951F, 0F, -0.33161256F));
        PartDefinition mount_10 = body.addOrReplaceChild("mount_10", CubeListBuilder.create()
                .texOffs(84, 139).addBox(-3F, -4F, -7F, 6F, 8F, 14F),
                PartPose.offsetAndRotation(-13F, -18F, -15F, 0.43633231F, 0F, -0.17453293F));
        PartDefinition mount_11 = body.addOrReplaceChild("mount_11", CubeListBuilder.create()
                .texOffs(20, 0).addBox(-2F, -6F, -2.5F, 4F, 12F, 5F),
                PartPose.offsetAndRotation(-6F, -23F, -5F, -0.17453293F, 0F, -0.20943951F));
        PartDefinition mount_12 = split.addOrReplaceChild("mount_12", CubeListBuilder.create()
                .texOffs(286, 37).addBox(-1.5F, -5.5F, -2F, 3F, 11F, 4F),
                PartPose.offsetAndRotation(4.6F, 13F, -12.3F, 0.10471976F, 0F, 0.31415927F));
        PartDefinition mount_13 = split.addOrReplaceChild("mount_13", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2F, -14.5F, -3F, 4F, 29F, 6F),
                PartPose.offsetAndRotation(9F, 8F, -8F, 0F, 0F, 0.33161256F));
        PartDefinition mount_14 = body.addOrReplaceChild("mount_14", CubeListBuilder.create()
                .texOffs(442, 94).addBox(-6F, -6F, -8F, 12F, 12F, 16F),
                PartPose.offsetAndRotation(15F, -10F, -14F, 0.17453293F, 0F, 0.2443461F));
        PartDefinition mount_15 = body.addOrReplaceChild("mount_15", CubeListBuilder.create()
                .texOffs(178, 98).addBox(-7F, -3.5F, -9F, 14F, 7F, 18F),
                PartPose.offsetAndRotation(16F, -14F, -14F, 0.20943951F, 0F, 0.33161256F));
        PartDefinition mount_16 = body.addOrReplaceChild("mount_16", CubeListBuilder.create()
                .texOffs(84, 139).addBox(-3F, -4F, -7F, 6F, 8F, 14F),
                PartPose.offsetAndRotation(13F, -18F, -15F, 0.43633231F, 0F, 0.17453293F));
        PartDefinition mount_17 = body.addOrReplaceChild("mount_17", CubeListBuilder.create()
                .texOffs(20, 0).addBox(-2F, -6F, -2.5F, 4F, 12F, 5F),
                PartPose.offsetAndRotation(6F, -23F, -5F, -0.17453293F, 0F, 0.20943951F));
        PartDefinition mount_18 = body.addOrReplaceChild("mount_18", CubeListBuilder.create()
                .texOffs(250, 84).addBox(-11F, -3.5F, -6F, 22F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -16F, -16F, 0.15707963F, 0F, 0F));
        PartDefinition mount_19 = body.addOrReplaceChild("mount_19", CubeListBuilder.create()
                .texOffs(482, 83).addBox(-3F, -6.5F, -3F, 6F, 13F, 6F),
                PartPose.offsetAndRotation(0F, -22.5F, -16F, -0.17453293F, 0F, 0F));
        PartDefinition mount_20 = body.addOrReplaceChild("mount_20", CubeListBuilder.create()
                .texOffs(208, 0).addBox(-11.5F, -3.5F, -6F, 23F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -18F, -6F, 0.15707963F, 0F, 0F));
        PartDefinition mount_21 = body.addOrReplaceChild("mount_21", CubeListBuilder.create()
                .texOffs(484, 36).addBox(-3F, -11F, -3F, 6F, 22F, 6F),
                PartPose.offsetAndRotation(0F, -29F, -6F, -0.17453293F, 0F, 0F));
        PartDefinition mount_22 = body.addOrReplaceChild("mount_22", CubeListBuilder.create()
                .texOffs(110, 98).addBox(-11F, -3.5F, -6F, 22F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -17F, 5F, 0.15707963F, 0F, 0F));
        PartDefinition mount_23 = body.addOrReplaceChild("mount_23", CubeListBuilder.create()
                .texOffs(170, 54).addBox(-3F, -7.5F, -3F, 6F, 15F, 6F),
                PartPose.offsetAndRotation(0F, -24.5F, 5F, -0.17453293F, 0F, 0F));
        PartDefinition mount_24 = body.addOrReplaceChild("mount_24", CubeListBuilder.create()
                .texOffs(0, 101).addBox(-10F, -3.5F, -6F, 20F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -15F, 15F, 0.15707963F, 0F, 0F));
        PartDefinition mount_25 = body.addOrReplaceChild("mount_25", CubeListBuilder.create()
                .texOffs(168, 151).addBox(-3F, -6F, -3F, 6F, 12F, 6F),
                PartPose.offsetAndRotation(0F, -21F, 15F, -0.17453293F, 0F, 0F));
        PartDefinition mount_26 = body.addOrReplaceChild("mount_26", CubeListBuilder.create()
                .texOffs(300, 117).addBox(-8F, -3.5F, -6F, 16F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -11F, 24F, 0.15707963F, 0F, 0F));
        PartDefinition mount_27 = body.addOrReplaceChild("mount_27", CubeListBuilder.create()
                .texOffs(324, 80).addBox(-3F, -4.5F, -3F, 6F, 9F, 6F),
                PartPose.offsetAndRotation(0F, -15.5F, 24F, -0.17453293F, 0F, 0F));
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(433, 46).addBox(-6F, -6.5F, -31F, 12F, 13F, 24F)
                .texOffs(408, 110).addBox(-2.4F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(346, 129).addBox(-8F, -9.2F, -21F, 16F, 6F, 10F)
                .texOffs(247, 145).addBox(-7F, -8.5F, -29.5F, 14F, 5F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.87266463F, 0F, 0F));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 67).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(197, 150).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(103, 117).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(0, 155).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(379, 82).addBox(-5F, -2F, -24F, 10F, 4F, 8F)
                .texOffs(308, 136).addBox(-4.5F, 7.1F, -27F, 9F, 2F, 18F)
                .texOffs(208, 0).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F)
                .texOffs(208, 0).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.87266463F, 0F, 0F));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(42, 67).addBox(-5F, 0.4F, -28F, 10F, 4F, 30F)
                .texOffs(256, 117).addBox(-4.5F, -0.6F, -27F, 9F, 2F, 26F)
                .texOffs(284, 156).addBox(-4.5F, -5F, -7.5F, 9F, 7F, 9F)
                .texOffs(387, 159).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(64, 151).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F)
                .texOffs(387, 159).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(64, 151).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition gorget = neck.addOrReplaceChild("gorget", CubeListBuilder.create()
                .texOffs(332, 70).addBox(-5.5F, -4.5F, -12.5F, 11F, 9F, 25F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition torn = neck.addOrReplaceChild("torn", CubeListBuilder.create()
                .texOffs(437, 122).addBox(-0.4F, -4.5F, -11.5F, 6F, 7F, 21F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition collar = neck.addOrReplaceChild("collar", CubeListBuilder.create()
                .texOffs(93, 0).addBox(-9.5F, -9F, -8F, 19F, 18F, 14F),
                PartPose.offsetAndRotation(0F, 0F, -5F, 0F, 0F, 0F));
        PartDefinition mount_33 = collar.addOrReplaceChild("mount_33", CubeListBuilder.create()
                .texOffs(20, 17).addBox(-2.5F, -5.5F, -2.5F, 5F, 11F, 5F),
                PartPose.offsetAndRotation(0F, -12F, -2F, 0.52359878F, 0F, 0F));
        PartDefinition mount_36 = neck.addOrReplaceChild("mount_36", CubeListBuilder.create()
                .texOffs(93, 0).addBox(-1.5F, -3.5F, -1.5F, 3F, 7F, 3F),
                PartPose.offsetAndRotation(0F, -9F, -25F, 0.61086524F, 0F, 0F));
        PartDefinition mount_37 = neck.addOrReplaceChild("mount_37", CubeListBuilder.create()
                .texOffs(494, 0).addBox(-2F, -4.5F, -2F, 4F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition mount_40 = head.addOrReplaceChild("mount_40", CubeListBuilder.create()
                .texOffs(0, 141).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_48 = head.addOrReplaceChild("mount_48", CubeListBuilder.create()
                .texOffs(108, 145).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_49 = head.addOrReplaceChild("mount_49", CubeListBuilder.create()
                .texOffs(320, 156).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_54 = head.addOrReplaceChild("mount_54", CubeListBuilder.create()
                .texOffs(108, 145).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_55 = head.addOrReplaceChild("mount_55", CubeListBuilder.create()
                .texOffs(320, 156).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition neck2 = body.addOrReplaceChild("neck2", CubeListBuilder.create()
                .texOffs(433, 46).addBox(-6F, -6.5F, -31F, 12F, 13F, 24F)
                .texOffs(408, 110).addBox(-6.6F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(346, 129).addBox(-8F, -9.2F, -21F, 16F, 6F, 10F)
                .texOffs(247, 145).addBox(-7F, -8.5F, -29.5F, 14F, 5F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.87266463F, 0F, 0F));
        PartDefinition head2 = neck2.addOrReplaceChild("head2", CubeListBuilder.create()
                .texOffs(0, 67).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(425, 150).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(103, 117).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(0, 155).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(379, 82).addBox(-5F, -2F, -24F, 10F, 4F, 8F)
                .texOffs(308, 136).addBox(-4.5F, 7.1F, -27F, 9F, 2F, 18F)
                .texOffs(208, 0).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F)
                .texOffs(208, 0).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.87266463F, 0F, 0F));
        PartDefinition jaw2 = head2.addOrReplaceChild("jaw2", CubeListBuilder.create()
                .texOffs(42, 67).addBox(-5F, 0.4F, -28F, 10F, 4F, 30F)
                .texOffs(256, 117).addBox(-4.5F, -0.6F, -27F, 9F, 2F, 26F)
                .texOffs(284, 156).addBox(-4.5F, -5F, -7.5F, 9F, 7F, 9F)
                .texOffs(387, 159).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(64, 151).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F)
                .texOffs(387, 159).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(64, 151).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition torn2 = neck2.addOrReplaceChild("torn2", CubeListBuilder.create()
                .texOffs(437, 122).addBox(-5.6F, -4.5F, -11.5F, 6F, 7F, 21F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition mount_65 = neck2.addOrReplaceChild("mount_65", CubeListBuilder.create()
                .texOffs(494, 0).addBox(-2F, -4.5F, -2F, 4F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition mount_68 = head2.addOrReplaceChild("mount_68", CubeListBuilder.create()
                .texOffs(0, 141).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_76 = head2.addOrReplaceChild("mount_76", CubeListBuilder.create()
                .texOffs(108, 145).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_77 = head2.addOrReplaceChild("mount_77", CubeListBuilder.create()
                .texOffs(320, 156).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_82 = head2.addOrReplaceChild("mount_82", CubeListBuilder.create()
                .texOffs(227, 159).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(-9F, -4F, -10F, 0.62831853F, -0.29670597F, 0F));
        PartDefinition mount_83 = head2.addOrReplaceChild("mount_83", CubeListBuilder.create()
                .texOffs(89, 161).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(-11F, -9F, -1F, -0.13962634F, 0.13962634F, 0F));
        PartDefinition mount_84 = head2.addOrReplaceChild("mount_84", CubeListBuilder.create()
                .texOffs(166, 98).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(-9F, -10F, 6F, 0.45378561F, 0.48869219F, 0F));
        PartDefinition mount_85 = head2.addOrReplaceChild("mount_85", CubeListBuilder.create()
                .texOffs(108, 145).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_86 = head2.addOrReplaceChild("mount_86", CubeListBuilder.create()
                .texOffs(320, 156).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition mount_91 = head2.addOrReplaceChild("mount_91", CubeListBuilder.create()
                .texOffs(227, 159).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(9F, -4F, -10F, 0.62831853F, 0.29670597F, 0F));
        PartDefinition mount_92 = head2.addOrReplaceChild("mount_92", CubeListBuilder.create()
                .texOffs(89, 161).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(11F, -9F, -1F, -0.13962634F, -0.13962634F, 0F));
        PartDefinition mount_93 = head2.addOrReplaceChild("mount_93", CubeListBuilder.create()
                .texOffs(166, 98).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(9F, -10F, 6F, 0.45378561F, -0.48869219F, 0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(404, 83).addBox(-7.5F, -7.5F, 1F, 15F, 15F, 12F)
                .texOffs(358, 104).addBox(-6.5F, -6.5F, 10F, 13F, 13F, 12F)
                .texOffs(173, 123).addBox(-5.5F, -5.5F, 19F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(0F, -8F, 22F, -0.26179939F, 0F, 0F));
        PartDefinition tail_tip = tail.addOrReplaceChild("tail_tip", CubeListBuilder.create()
                .texOffs(470, 122).addBox(-4.5F, -4.5F, -3F, 9F, 9F, 12F)
                .texOffs(92, 67).addBox(-6F, -6F, 4.5F, 12F, 12F, 5F)
                .texOffs(54, 128).addBox(-5.5F, -5.5F, 7.5F, 11F, 11F, 11F)
                .texOffs(379, 70).addBox(-9.5F, -3F, 9.8F, 19F, 6F, 6F)
                .texOffs(425, 37).addBox(-3F, -9.5F, 10F, 6F, 19F, 6F)
                .texOffs(249, 159).addBox(-3.5F, -3.5F, 15F, 7F, 7F, 6F),
                PartPose.offsetAndRotation(0F, 0F, 30F, -0.05235988F, 0F, 0F));
        PartDefinition mount_95 = tail.addOrReplaceChild("mount_95", CubeListBuilder.create()
                .texOffs(170, 75).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -7.5F, 7F, -0.27925268F, 0F, 0F));
        PartDefinition mount_97 = tail.addOrReplaceChild("mount_97", CubeListBuilder.create()
                .texOffs(446, 83).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -6.5F, 16F, -0.27925268F, 0F, 0F));
        PartDefinition mount_99 = tail.addOrReplaceChild("mount_99", CubeListBuilder.create()
                .texOffs(122, 87).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -5.5F, 25F, -0.27925268F, 0F, 0F));
        PartDefinition mount_101 = tail_tip.addOrReplaceChild("mount_101", CubeListBuilder.create()
                .texOffs(142, 87).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -4.5F, 3F, -0.27925268F, 0F, 0F));
        PartDefinition wing_left = body.addOrReplaceChild("wing_left", CubeListBuilder.create()
                .texOffs(210, 74).addBox(-1.5F, -2.5F, -2.5F, 37F, 5F, 5F)
                .texOffs(224, 98).addBox(30.5F, -3.5F, -3.5F, 7F, 7F, 7F)
                .texOffs(204, 129).addBox(-0.5F, -2.3F, -1.5F, 9F, 4F, 17F)
                .texOffs(344, 145).addBox(8.1F, -0.6F, 0.1F, 8F, 1F, 18F)
                .texOffs(357, 37).addBox(16F, -0.5F, 0F, 18F, 1F, 32F),
                PartPose.offsetAndRotation(11F, -19F, -8F, -1.20427718F, -0.75049158F, -0.45378561F));
        PartDefinition wing_left_tip = wing_left.addOrReplaceChild("wing_left_tip", CubeListBuilder.create()
                .texOffs(242, 0).addBox(0.15F, -0.65F, 0.1F, 26F, 1F, 36F)
                .texOffs(162, 54).addBox(-2F, -2F, -2F, 4F, 4F, 40F),
                PartPose.offsetAndRotation(34F, 0F, 0F, 0.05235988F, -0.54105207F, -0.38397244F));
        PartDefinition mount_113 = wing_left_tip.addOrReplaceChild("mount_113", CubeListBuilder.create()
                .texOffs(208, 19).addBox(-14.5F, -2F, -2F, 29F, 4F, 4F),
                PartPose.offsetAndRotation(13F, -0.2F, 5F, 0F, -0.38397244F, 0F));
        PartDefinition mount_114 = wing_left.addOrReplaceChild("mount_114", CubeListBuilder.create()
                .texOffs(284, 80).addBox(-1.5F, -1.5F, -17F, 3F, 3F, 34F),
                PartPose.offsetAndRotation(30F, 0.3F, 16F, 0F, 0.20943951F, 0F));
        PartDefinition mount_116 = wing_left_tip.addOrReplaceChild("mount_116", CubeListBuilder.create()
                .texOffs(136, 117).addBox(-1.5F, -1.5F, -15.5F, 3F, 3F, 31F),
                PartPose.offsetAndRotation(11F, 0F, 12F, 0F, 0.76794487F, 0F));
        PartDefinition leg_front_left = body.addOrReplaceChild("leg_front_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_left = leg_front_left.addOrReplaceChild("shin_front_left", CubeListBuilder.create()
                .texOffs(0, 120).addBox(-6F, 11F, -15.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-5.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-5F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-1F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-0.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(3.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(4F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(9F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_117 = leg_front_left.addOrReplaceChild("mount_117", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(6F, 7F, 0F, -0.27925268F, 0F, -0.33161256F));
        PartDefinition mount_118 = leg_front_left.addOrReplaceChild("mount_118", CubeListBuilder.create()
                .texOffs(64, 103).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(9F, 14F, -5F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_119 = shin_front_left.addOrReplaceChild("mount_119", CubeListBuilder.create()
                .texOffs(242, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_120 = shin_front_left.addOrReplaceChild("mount_120", CubeListBuilder.create()
                .texOffs(39, 150).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_left = body.addOrReplaceChild("leg_back_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_left = leg_back_left.addOrReplaceChild("shin_back_left", CubeListBuilder.create()
                .texOffs(0, 120).addBox(-6F, 11F, -1.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-5.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-5F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-1F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-0.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(3.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(4F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(8F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_128 = leg_back_left.addOrReplaceChild("mount_128", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(5F, 7F, 0F, -0.15707963F, 0F, -0.33161256F));
        PartDefinition mount_129 = leg_back_left.addOrReplaceChild("mount_129", CubeListBuilder.create()
                .texOffs(64, 103).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(8F, 14F, -2F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_130 = leg_back_left.addOrReplaceChild("mount_130", CubeListBuilder.create()
                .texOffs(387, 138).addBox(-4F, -5F, -5.5F, 8F, 10F, 11F),
                PartPose.offsetAndRotation(6.4F, 2F, 1F, 0.52359878F, 0F, 0.41887902F));
        PartDefinition mount_131 = shin_back_left.addOrReplaceChild("mount_131", CubeListBuilder.create()
                .texOffs(242, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_132 = shin_back_left.addOrReplaceChild("mount_132", CubeListBuilder.create()
                .texOffs(469, 150).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(1F, 7F, 5F, -0.34906585F, 0F, 0F));
        PartDefinition wing_right = body.addOrReplaceChild("wing_right", CubeListBuilder.create()
                .texOffs(210, 74).addBox(-35.5F, -2.5F, -2.5F, 37F, 5F, 5F)
                .texOffs(224, 98).addBox(-37.5F, -3.5F, -3.5F, 7F, 7F, 7F)
                .texOffs(204, 129).addBox(-8.5F, -2.3F, -1.5F, 9F, 4F, 17F)
                .texOffs(134, 151).addBox(-16.1F, -0.6F, 0.1F, 8F, 1F, 18F)
                .texOffs(102, 54).addBox(-34F, -0.5F, 0F, 18F, 1F, 32F),
                PartPose.offsetAndRotation(-11F, -19F, -8F, -1.20427718F, 0.75049158F, 0.45378561F));
        PartDefinition wing_right_tip = wing_right.addOrReplaceChild("wing_right_tip", CubeListBuilder.create()
                .texOffs(366, 0).addBox(-26.15F, -0.65F, 0.1F, 26F, 1F, 36F)
                .texOffs(162, 54).addBox(-2F, -2F, -2F, 4F, 4F, 40F),
                PartPose.offsetAndRotation(-34F, 0F, 0F, 0.05235988F, 0.54105207F, 0.38397244F));
        PartDefinition mount_146 = wing_right_tip.addOrReplaceChild("mount_146", CubeListBuilder.create()
                .texOffs(208, 19).addBox(-14.5F, -2F, -2F, 29F, 4F, 4F),
                PartPose.offsetAndRotation(-13F, -0.2F, 5F, 0F, 0.38397244F, 0F));
        PartDefinition mount_147 = wing_right.addOrReplaceChild("mount_147", CubeListBuilder.create()
                .texOffs(284, 80).addBox(-1.5F, -1.5F, -17F, 3F, 3F, 34F),
                PartPose.offsetAndRotation(-30F, 0.3F, 16F, 0F, -0.20943951F, 0F));
        PartDefinition mount_149 = wing_right_tip.addOrReplaceChild("mount_149", CubeListBuilder.create()
                .texOffs(136, 117).addBox(-1.5F, -1.5F, -15.5F, 3F, 3F, 31F),
                PartPose.offsetAndRotation(-11F, 0F, 12F, 0F, -0.76794487F, 0F));
        PartDefinition leg_front_right = body.addOrReplaceChild("leg_front_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_right = leg_front_right.addOrReplaceChild("shin_front_right", CubeListBuilder.create()
                .texOffs(0, 120).addBox(-8F, 11F, -15.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-7.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-7F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-3F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-2.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(1.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(2F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-9F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_150 = leg_front_right.addOrReplaceChild("mount_150", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(-6F, 7F, 0F, -0.27925268F, 0F, 0.33161256F));
        PartDefinition mount_151 = leg_front_right.addOrReplaceChild("mount_151", CubeListBuilder.create()
                .texOffs(64, 103).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(-9F, 14F, -5F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_152 = shin_front_right.addOrReplaceChild("mount_152", CubeListBuilder.create()
                .texOffs(242, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(-1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_153 = shin_front_right.addOrReplaceChild("mount_153", CubeListBuilder.create()
                .texOffs(39, 150).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(-1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_right = body.addOrReplaceChild("leg_back_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_right = leg_back_right.addOrReplaceChild("shin_back_right", CubeListBuilder.create()
                .texOffs(0, 120).addBox(-8F, 11F, -1.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-7.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-7F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-3F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(-2.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(1.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(52, 101).addBox(2F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-8F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_161 = leg_back_right.addOrReplaceChild("mount_161", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(-5F, 7F, 0F, -0.15707963F, 0F, 0.33161256F));
        PartDefinition mount_162 = leg_back_right.addOrReplaceChild("mount_162", CubeListBuilder.create()
                .texOffs(64, 103).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(-8F, 14F, -2F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_163 = leg_back_right.addOrReplaceChild("mount_163", CubeListBuilder.create()
                .texOffs(387, 138).addBox(-4F, -5F, -5.5F, 8F, 10F, 11F),
                PartPose.offsetAndRotation(-6.4F, 2F, 1F, 0.52359878F, 0F, -0.41887902F));
        PartDefinition mount_164 = shin_back_right.addOrReplaceChild("mount_164", CubeListBuilder.create()
                .texOffs(242, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(-1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_165 = shin_back_right.addOrReplaceChild("mount_165", CubeListBuilder.create()
                .texOffs(469, 150).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(-1F, 7F, 5F, -0.34906585F, 0F, 0F));
        return LayerDefinition.create(mesh, 512, 512);
    }
}
