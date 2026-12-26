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
                .texOffs(56, 86).addBox(-6F, -6F, -8F, 12F, 12F, 16F),
                PartPose.offsetAndRotation(-15F, -10F, -14F, 0.17453293F, 0F, -0.2443461F));
        PartDefinition mount_9 = body.addOrReplaceChild("mount_9", CubeListBuilder.create()
                .texOffs(112, 87).addBox(-7F, -3.5F, -9F, 14F, 7F, 18F),
                PartPose.offsetAndRotation(-16F, -14F, -14F, 0.20943951F, 0F, -0.33161256F));
        PartDefinition mount_10 = body.addOrReplaceChild("mount_10", CubeListBuilder.create()
                .texOffs(75, 140).addBox(-3F, -4F, -7F, 6F, 8F, 14F),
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
                .texOffs(56, 86).addBox(-6F, -6F, -8F, 12F, 12F, 16F),
                PartPose.offsetAndRotation(15F, -10F, -14F, 0.17453293F, 0F, 0.2443461F));
        PartDefinition mount_15 = body.addOrReplaceChild("mount_15", CubeListBuilder.create()
                .texOffs(112, 87).addBox(-7F, -3.5F, -9F, 14F, 7F, 18F),
                PartPose.offsetAndRotation(16F, -14F, -14F, 0.20943951F, 0F, 0.33161256F));
        PartDefinition mount_16 = body.addOrReplaceChild("mount_16", CubeListBuilder.create()
                .texOffs(75, 140).addBox(-3F, -4F, -7F, 6F, 8F, 14F),
                PartPose.offsetAndRotation(13F, -18F, -15F, 0.43633231F, 0F, 0.17453293F));
        PartDefinition mount_17 = body.addOrReplaceChild("mount_17", CubeListBuilder.create()
                .texOffs(20, 0).addBox(-2F, -6F, -2.5F, 4F, 12F, 5F),
                PartPose.offsetAndRotation(6F, -23F, -5F, -0.17453293F, 0F, 0.20943951F));
        PartDefinition mount_18 = body.addOrReplaceChild("mount_18", CubeListBuilder.create()
                .texOffs(53, 67).addBox(-11F, -3.5F, -6F, 22F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -16F, -16F, 0.15707963F, 0F, 0F));
        PartDefinition mount_19 = body.addOrReplaceChild("mount_19", CubeListBuilder.create()
                .texOffs(479, 146).addBox(-3F, -6.5F, -3F, 6F, 13F, 6F),
                PartPose.offsetAndRotation(0F, -22.5F, -16F, -0.17453293F, 0F, 0F));
        PartDefinition mount_20 = body.addOrReplaceChild("mount_20", CubeListBuilder.create()
                .texOffs(208, 0).addBox(-11.5F, -3.5F, -6F, 23F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -18F, -6F, 0.15707963F, 0F, 0F));
        PartDefinition mount_21 = body.addOrReplaceChild("mount_21", CubeListBuilder.create()
                .texOffs(484, 36).addBox(-3F, -11F, -3F, 6F, 22F, 6F),
                PartPose.offsetAndRotation(0F, -29F, -6F, -0.17453293F, 0F, 0F));
        PartDefinition mount_22 = body.addOrReplaceChild("mount_22", CubeListBuilder.create()
                .texOffs(250, 84).addBox(-11F, -3.5F, -6F, 22F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -17F, 5F, 0.15707963F, 0F, 0F));
        PartDefinition mount_23 = body.addOrReplaceChild("mount_23", CubeListBuilder.create()
                .texOffs(170, 54).addBox(-3F, -7.5F, -3F, 6F, 15F, 6F),
                PartPose.offsetAndRotation(0F, -24.5F, 5F, -0.17453293F, 0F, 0F));
        PartDefinition mount_24 = body.addOrReplaceChild("mount_24", CubeListBuilder.create()
                .texOffs(176, 98).addBox(-10F, -3.5F, -6F, 20F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -15F, 15F, 0.15707963F, 0F, 0F));
        PartDefinition mount_25 = body.addOrReplaceChild("mount_25", CubeListBuilder.create()
                .texOffs(155, 150).addBox(-3F, -6F, -3F, 6F, 12F, 6F),
                PartPose.offsetAndRotation(0F, -21F, 15F, -0.17453293F, 0F, 0F));
        PartDefinition mount_26 = body.addOrReplaceChild("mount_26", CubeListBuilder.create()
                .texOffs(455, 114).addBox(-8F, -3.5F, -6F, 16F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -11F, 24F, 0.15707963F, 0F, 0F));
        PartDefinition mount_27 = body.addOrReplaceChild("mount_27", CubeListBuilder.create()
                .texOffs(324, 80).addBox(-3F, -4.5F, -3F, 6F, 9F, 6F),
                PartPose.offsetAndRotation(0F, -15.5F, 24F, -0.17453293F, 0F, 0F));
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(433, 46).addBox(-6F, -6.5F, -31F, 12F, 13F, 24F)
                .texOffs(96, 112).addBox(-2.4F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(237, 132).addBox(-8F, -9.2F, -21F, 16F, 6F, 10F)
                .texOffs(174, 142).addBox(-7F, -8.5F, -29.5F, 14F, 5F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.87266463F, 0F, 0F));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 67).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(68, 114).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(391, 114).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(348, 150).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(379, 82).addBox(-5F, -2F, -24F, 10F, 4F, 8F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.87266463F, 0F, 0F));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(433, 85).addBox(-5F, 1.4F, -24F, 10F, 4F, 25F)
                .texOffs(183, 117).addBox(-4.5F, 0.4F, -23F, 9F, 2F, 23F)
                .texOffs(377, 150).addBox(-6F, 1.7F, -21.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(-5.2F, 0.6F, -24.8F, 2F, 5F, 3F)
                .texOffs(377, 150).addBox(4F, 1.7F, -21.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(3.2F, 0.6F, -24.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 7F, -4F, 0F, 0F, 0F));
        PartDefinition gorget = neck.addOrReplaceChild("gorget", CubeListBuilder.create()
                .texOffs(332, 70).addBox(-5.5F, -4.5F, -12.5F, 11F, 9F, 25F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition torn = neck.addOrReplaceChild("torn", CubeListBuilder.create()
                .texOffs(35, 114).addBox(-0.4F, -4.5F, -11.5F, 6F, 7F, 21F),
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
                .texOffs(447, 133).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_46 = head.addOrReplaceChild("mount_46", CubeListBuilder.create()
                .texOffs(273, 140).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_47 = head.addOrReplaceChild("mount_47", CubeListBuilder.create()
                .texOffs(242, 149).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_50 = head.addOrReplaceChild("mount_50", CubeListBuilder.create()
                .texOffs(273, 140).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_51 = head.addOrReplaceChild("mount_51", CubeListBuilder.create()
                .texOffs(242, 149).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition neck2 = body.addOrReplaceChild("neck2", CubeListBuilder.create()
                .texOffs(433, 46).addBox(-6F, -6.5F, -31F, 12F, 13F, 24F)
                .texOffs(96, 112).addBox(-6.6F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(237, 132).addBox(-8F, -9.2F, -21F, 16F, 6F, 10F)
                .texOffs(174, 142).addBox(-7F, -8.5F, -29.5F, 14F, 5F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.87266463F, 0F, 0F));
        PartDefinition head2 = neck2.addOrReplaceChild("head2", CubeListBuilder.create()
                .texOffs(0, 67).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(0, 146).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(391, 114).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(348, 150).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(379, 82).addBox(-5F, -2F, -24F, 10F, 4F, 8F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.87266463F, 0F, 0F));
        PartDefinition jaw2 = head2.addOrReplaceChild("jaw2", CubeListBuilder.create()
                .texOffs(433, 85).addBox(-5F, 1.4F, -24F, 10F, 4F, 25F)
                .texOffs(183, 117).addBox(-4.5F, 0.4F, -23F, 9F, 2F, 23F)
                .texOffs(377, 150).addBox(-6F, 1.7F, -21.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(-5.2F, 0.6F, -24.8F, 2F, 5F, 3F)
                .texOffs(377, 150).addBox(4F, 1.7F, -21.5F, 2F, 3F, 15F)
                .texOffs(208, 0).addBox(3.2F, 0.6F, -24.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 7F, -4F, 0F, 0F, 0F));
        PartDefinition torn2 = neck2.addOrReplaceChild("torn2", CubeListBuilder.create()
                .texOffs(35, 114).addBox(-5.6F, -4.5F, -11.5F, 6F, 7F, 21F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition mount_59 = neck2.addOrReplaceChild("mount_59", CubeListBuilder.create()
                .texOffs(494, 0).addBox(-2F, -4.5F, -2F, 4F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition mount_62 = head2.addOrReplaceChild("mount_62", CubeListBuilder.create()
                .texOffs(447, 133).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_68 = head2.addOrReplaceChild("mount_68", CubeListBuilder.create()
                .texOffs(273, 140).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_69 = head2.addOrReplaceChild("mount_69", CubeListBuilder.create()
                .texOffs(242, 149).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_72 = head2.addOrReplaceChild("mount_72", CubeListBuilder.create()
                .texOffs(303, 151).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(-9F, -4F, -10F, 0.62831853F, -0.29670597F, 0F));
        PartDefinition mount_73 = head2.addOrReplaceChild("mount_73", CubeListBuilder.create()
                .texOffs(411, 157).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(-11F, -9F, -1F, -0.13962634F, 0.13962634F, 0F));
        PartDefinition mount_74 = head2.addOrReplaceChild("mount_74", CubeListBuilder.create()
                .texOffs(109, 67).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(-9F, -10F, 6F, 0.45378561F, 0.48869219F, 0F));
        PartDefinition mount_75 = head2.addOrReplaceChild("mount_75", CubeListBuilder.create()
                .texOffs(273, 140).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_76 = head2.addOrReplaceChild("mount_76", CubeListBuilder.create()
                .texOffs(242, 149).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition mount_79 = head2.addOrReplaceChild("mount_79", CubeListBuilder.create()
                .texOffs(303, 151).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(9F, -4F, -10F, 0.62831853F, 0.29670597F, 0F));
        PartDefinition mount_80 = head2.addOrReplaceChild("mount_80", CubeListBuilder.create()
                .texOffs(411, 157).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(11F, -9F, -1F, -0.13962634F, -0.13962634F, 0F));
        PartDefinition mount_81 = head2.addOrReplaceChild("mount_81", CubeListBuilder.create()
                .texOffs(109, 67).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(9F, -10F, 6F, 0.45378561F, -0.48869219F, 0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(404, 83).addBox(-7.5F, -7.5F, 1F, 15F, 15F, 12F)
                .texOffs(358, 104).addBox(-6.5F, -6.5F, 10F, 13F, 13F, 12F)
                .texOffs(280, 117).addBox(-5.5F, -5.5F, 19F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(0F, -8F, 22F, -0.26179939F, 0F, 0F));
        PartDefinition tail_tip = tail.addOrReplaceChild("tail_tip", CubeListBuilder.create()
                .texOffs(359, 129).addBox(-4.5F, -4.5F, -3F, 9F, 9F, 12F)
                .texOffs(478, 83).addBox(-6F, -6F, 4.5F, 12F, 12F, 5F)
                .texOffs(315, 129).addBox(-5.5F, -5.5F, 7.5F, 11F, 11F, 11F)
                .texOffs(379, 70).addBox(-9.5F, -3F, 9.8F, 19F, 6F, 6F)
                .texOffs(425, 37).addBox(-3F, -9.5F, 10F, 6F, 19F, 6F)
                .texOffs(179, 156).addBox(-3.5F, -3.5F, 15F, 7F, 7F, 6F),
                PartPose.offsetAndRotation(0F, 0F, 30F, -0.05235988F, 0F, 0F));
        PartDefinition mount_83 = tail.addOrReplaceChild("mount_83", CubeListBuilder.create()
                .texOffs(170, 75).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -7.5F, 7F, -0.27925268F, 0F, 0F));
        PartDefinition mount_85 = tail.addOrReplaceChild("mount_85", CubeListBuilder.create()
                .texOffs(228, 98).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -6.5F, 16F, -0.27925268F, 0F, 0F));
        PartDefinition mount_87 = tail.addOrReplaceChild("mount_87", CubeListBuilder.create()
                .texOffs(280, 103).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -5.5F, 25F, -0.27925268F, 0F, 0F));
        PartDefinition mount_89 = tail_tip.addOrReplaceChild("mount_89", CubeListBuilder.create()
                .texOffs(438, 114).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -4.5F, 3F, -0.27925268F, 0F, 0F));
        PartDefinition wing_left = body.addOrReplaceChild("wing_left", CubeListBuilder.create()
                .texOffs(210, 74).addBox(-1.5F, -2.5F, -2.5F, 37F, 5F, 5F)
                .texOffs(96, 87).addBox(30.5F, -3.5F, -3.5F, 7F, 7F, 7F)
                .texOffs(0, 125).addBox(-0.5F, -2.3F, -1.5F, 9F, 4F, 17F)
                .texOffs(202, 142).addBox(8.1F, -0.6F, 0.1F, 8F, 1F, 18F)
                .texOffs(357, 37).addBox(16F, -0.5F, 0F, 18F, 1F, 32F),
                PartPose.offsetAndRotation(11F, -19F, -8F, -1.20427718F, -0.75049158F, -0.45378561F));
        PartDefinition wing_left_tip = wing_left.addOrReplaceChild("wing_left_tip", CubeListBuilder.create()
                .texOffs(242, 0).addBox(0.15F, -0.65F, 0.1F, 26F, 1F, 36F)
                .texOffs(162, 54).addBox(-2F, -2F, -2F, 4F, 4F, 40F),
                PartPose.offsetAndRotation(34F, 0F, 0F, 0.05235988F, -0.54105207F, -0.38397244F));
        PartDefinition mount_101 = wing_left_tip.addOrReplaceChild("mount_101", CubeListBuilder.create()
                .texOffs(208, 19).addBox(-14.5F, -2F, -2F, 29F, 4F, 4F),
                PartPose.offsetAndRotation(13F, -0.2F, 5F, 0F, -0.38397244F, 0F));
        PartDefinition mount_102 = wing_left.addOrReplaceChild("mount_102", CubeListBuilder.create()
                .texOffs(284, 80).addBox(-1.5F, -1.5F, -17F, 3F, 3F, 34F),
                PartPose.offsetAndRotation(30F, 0.3F, 16F, 0F, 0.20943951F, 0F));
        PartDefinition mount_104 = wing_left_tip.addOrReplaceChild("mount_104", CubeListBuilder.create()
                .texOffs(115, 112).addBox(-1.5F, -1.5F, -15.5F, 3F, 3F, 31F),
                PartPose.offsetAndRotation(11F, 0F, 12F, 0F, 0.76794487F, 0F));
        PartDefinition leg_front_left = body.addOrReplaceChild("leg_front_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_left = leg_front_left.addOrReplaceChild("shin_front_left", CubeListBuilder.create()
                .texOffs(152, 117).addBox(-6F, 11F, -15.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-5.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-5F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-1F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-0.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(3.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(4F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(9F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_105 = leg_front_left.addOrReplaceChild("mount_105", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(6F, 7F, 0F, -0.27925268F, 0F, -0.33161256F));
        PartDefinition mount_106 = leg_front_left.addOrReplaceChild("mount_106", CubeListBuilder.create()
                .texOffs(0, 97).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(9F, 14F, -5F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_107 = shin_front_left.addOrReplaceChild("mount_107", CubeListBuilder.create()
                .texOffs(240, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_108 = shin_front_left.addOrReplaceChild("mount_108", CubeListBuilder.create()
                .texOffs(115, 146).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_left = body.addOrReplaceChild("leg_back_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_left = leg_back_left.addOrReplaceChild("shin_back_left", CubeListBuilder.create()
                .texOffs(152, 117).addBox(-6F, 11F, -1.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-5.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-5F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-1F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-0.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(3.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(4F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(8F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_116 = leg_back_left.addOrReplaceChild("mount_116", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(5F, 7F, 0F, -0.15707963F, 0F, -0.33161256F));
        PartDefinition mount_117 = leg_back_left.addOrReplaceChild("mount_117", CubeListBuilder.create()
                .texOffs(0, 97).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(8F, 14F, -2F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_118 = leg_back_left.addOrReplaceChild("mount_118", CubeListBuilder.create()
                .texOffs(401, 136).addBox(-4F, -5F, -5.5F, 8F, 10F, 11F),
                PartPose.offsetAndRotation(6.4F, 2F, 1F, 0.52359878F, 0F, 0.41887902F));
        PartDefinition mount_119 = shin_back_left.addOrReplaceChild("mount_119", CubeListBuilder.create()
                .texOffs(240, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_120 = shin_back_left.addOrReplaceChild("mount_120", CubeListBuilder.create()
                .texOffs(439, 146).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(1F, 7F, 5F, -0.34906585F, 0F, 0F));
        PartDefinition wing_right = body.addOrReplaceChild("wing_right", CubeListBuilder.create()
                .texOffs(210, 74).addBox(-35.5F, -2.5F, -2.5F, 37F, 5F, 5F)
                .texOffs(96, 87).addBox(-37.5F, -3.5F, -3.5F, 7F, 7F, 7F)
                .texOffs(0, 125).addBox(-8.5F, -2.3F, -1.5F, 9F, 4F, 17F)
                .texOffs(34, 144).addBox(-16.1F, -0.6F, 0.1F, 8F, 1F, 18F)
                .texOffs(102, 54).addBox(-34F, -0.5F, 0F, 18F, 1F, 32F),
                PartPose.offsetAndRotation(-11F, -19F, -8F, -1.20427718F, 0.75049158F, 0.45378561F));
        PartDefinition wing_right_tip = wing_right.addOrReplaceChild("wing_right_tip", CubeListBuilder.create()
                .texOffs(366, 0).addBox(-26.15F, -0.65F, 0.1F, 26F, 1F, 36F)
                .texOffs(162, 54).addBox(-2F, -2F, -2F, 4F, 4F, 40F),
                PartPose.offsetAndRotation(-34F, 0F, 0F, 0.05235988F, 0.54105207F, 0.38397244F));
        PartDefinition mount_134 = wing_right_tip.addOrReplaceChild("mount_134", CubeListBuilder.create()
                .texOffs(208, 19).addBox(-14.5F, -2F, -2F, 29F, 4F, 4F),
                PartPose.offsetAndRotation(-13F, -0.2F, 5F, 0F, 0.38397244F, 0F));
        PartDefinition mount_135 = wing_right.addOrReplaceChild("mount_135", CubeListBuilder.create()
                .texOffs(284, 80).addBox(-1.5F, -1.5F, -17F, 3F, 3F, 34F),
                PartPose.offsetAndRotation(-30F, 0.3F, 16F, 0F, -0.20943951F, 0F));
        PartDefinition mount_137 = wing_right_tip.addOrReplaceChild("mount_137", CubeListBuilder.create()
                .texOffs(115, 112).addBox(-1.5F, -1.5F, -15.5F, 3F, 3F, 31F),
                PartPose.offsetAndRotation(-11F, 0F, 12F, 0F, -0.76794487F, 0F));
        PartDefinition leg_front_right = body.addOrReplaceChild("leg_front_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_right = leg_front_right.addOrReplaceChild("shin_front_right", CubeListBuilder.create()
                .texOffs(152, 117).addBox(-8F, 11F, -15.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-7.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-7F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-3F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-2.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(1.4F, 10.3F, -17.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(2F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-9F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_138 = leg_front_right.addOrReplaceChild("mount_138", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(-6F, 7F, 0F, -0.27925268F, 0F, 0.33161256F));
        PartDefinition mount_139 = leg_front_right.addOrReplaceChild("mount_139", CubeListBuilder.create()
                .texOffs(0, 97).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(-9F, 14F, -5F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_140 = shin_front_right.addOrReplaceChild("mount_140", CubeListBuilder.create()
                .texOffs(240, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(-1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_141 = shin_front_right.addOrReplaceChild("mount_141", CubeListBuilder.create()
                .texOffs(115, 146).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(-1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_right = body.addOrReplaceChild("leg_back_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_right = leg_back_right.addOrReplaceChild("shin_back_right", CubeListBuilder.create()
                .texOffs(152, 117).addBox(-8F, 11F, -1.65F, 14F, 8F, 13F)
                .texOffs(145, 0).addBox(-7.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-7F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(-3F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(-2.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(145, 0).addBox(1.4F, 10.3F, -3.7F, 4F, 7F, 7F)
                .texOffs(314, 117).addBox(2F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-8F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_149 = leg_back_right.addOrReplaceChild("mount_149", CubeListBuilder.create()
                .texOffs(454, 0).addBox(-6.5F, -11F, -7F, 13F, 22F, 14F),
                PartPose.offsetAndRotation(-5F, 7F, 0F, -0.15707963F, 0F, 0.33161256F));
        PartDefinition mount_150 = leg_back_right.addOrReplaceChild("mount_150", CubeListBuilder.create()
                .texOffs(0, 97).addBox(-7F, -5.5F, -7F, 14F, 11F, 14F),
                PartPose.offsetAndRotation(-8F, 14F, -2F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_151 = leg_back_right.addOrReplaceChild("mount_151", CubeListBuilder.create()
                .texOffs(401, 136).addBox(-4F, -5F, -5.5F, 8F, 10F, 11F),
                PartPose.offsetAndRotation(-6.4F, 2F, 1F, 0.52359878F, 0F, -0.41887902F));
        PartDefinition mount_152 = shin_back_right.addOrReplaceChild("mount_152", CubeListBuilder.create()
                .texOffs(240, 103).addBox(-5F, -9F, -5F, 10F, 18F, 10F),
                PartPose.offsetAndRotation(-1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_153 = shin_back_right.addOrReplaceChild("mount_153", CubeListBuilder.create()
                .texOffs(439, 146).addBox(-5.5F, -3.5F, -4.5F, 11F, 7F, 9F),
                PartPose.offsetAndRotation(-1F, 7F, 5F, -0.34906585F, 0F, 0F));
        return LayerDefinition.create(mesh, 512, 512);
    }
}
