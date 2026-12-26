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
                .texOffs(82, 50).addBox(-8F, -15.5F, 2.5F, 16F, 17F, 17F)
                .texOffs(400, 57).addBox(-8.5F, -15.5F, 14F, 17F, 17F, 12F)
                .texOffs(0, 50).addBox(-7.5F, 0F, -18F, 15F, 10F, 26F),
                PartPose.offsetAndRotation(0F, -12F, 0F, 0F, 0F, 0F));
        PartDefinition breast = body.addOrReplaceChild("breast", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0F, 0F, -19F, 0F, 0F, 0F));
        PartDefinition mount_4 = breast.addOrReplaceChild("mount_4", CubeListBuilder.create()
                .texOffs(346, 57).addBox(-8.5F, -10.5F, -5F, 17F, 21F, 10F),
                PartPose.offsetAndRotation(0F, 2F, 0F, -0.2443461F, 0F, 0F));
        PartDefinition split = body.addOrReplaceChild("split", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6.5F, -9.5F, -8F, 13F, 27F, 10F),
                PartPose.offsetAndRotation(0F, -2F, -20F, 0F, 0F, 0F));
        PartDefinition mount_6 = split.addOrReplaceChild("mount_6", CubeListBuilder.create()
                .texOffs(469, 0).addBox(-2.5F, -10.5F, -3F, 5F, 21F, 6F),
                PartPose.offsetAndRotation(0F, 8F, -10F, -0.17453293F, 0F, -0.15707963F));
        PartDefinition mount_7 = split.addOrReplaceChild("mount_7", CubeListBuilder.create()
                .texOffs(469, 27).addBox(-1.5F, -5.5F, -2F, 3F, 11F, 4F),
                PartPose.offsetAndRotation(-4.2F, 10F, -10.3F, 0.10471976F, 0F, -0.31415927F));
        PartDefinition mount_8 = split.addOrReplaceChild("mount_8", CubeListBuilder.create()
                .texOffs(311, 0).addBox(-1.5F, -12F, -3F, 3F, 24F, 6F),
                PartPose.offsetAndRotation(-7.5F, 5F, -7F, 0F, 0F, -0.33161256F));
        PartDefinition mount_9 = body.addOrReplaceChild("mount_9", CubeListBuilder.create()
                .texOffs(0, 117).addBox(-4.5F, -5.5F, -7F, 9F, 11F, 14F),
                PartPose.offsetAndRotation(-12F, -11F, -13F, 0.17453293F, 0F, -0.2443461F));
        PartDefinition mount_10 = body.addOrReplaceChild("mount_10", CubeListBuilder.create()
                .texOffs(430, 129).addBox(-5.5F, -3F, -8F, 11F, 6F, 16F),
                PartPose.offsetAndRotation(-12.6F, -14.5F, -13F, 0.20943951F, 0F, -0.33161256F));
        PartDefinition mount_11 = body.addOrReplaceChild("mount_11", CubeListBuilder.create()
                .texOffs(325, 152).addBox(-2.5F, -3.5F, -6F, 5F, 7F, 12F),
                PartPose.offsetAndRotation(-10.6F, -18F, -14F, 0.43633231F, 0F, -0.17453293F));
        PartDefinition mount_12 = body.addOrReplaceChild("mount_12", CubeListBuilder.create()
                .texOffs(491, 0).addBox(-2F, -6F, -2.5F, 4F, 12F, 5F),
                PartPose.offsetAndRotation(-6F, -23F, -5F, -0.17453293F, 0F, -0.20943951F));
        PartDefinition mount_13 = split.addOrReplaceChild("mount_13", CubeListBuilder.create()
                .texOffs(469, 27).addBox(-1.5F, -5.5F, -2F, 3F, 11F, 4F),
                PartPose.offsetAndRotation(4.2F, 10F, -10.3F, 0.10471976F, 0F, 0.31415927F));
        PartDefinition mount_14 = split.addOrReplaceChild("mount_14", CubeListBuilder.create()
                .texOffs(311, 0).addBox(-1.5F, -12F, -3F, 3F, 24F, 6F),
                PartPose.offsetAndRotation(7.5F, 5F, -7F, 0F, 0F, 0.33161256F));
        PartDefinition mount_15 = body.addOrReplaceChild("mount_15", CubeListBuilder.create()
                .texOffs(0, 117).addBox(-4.5F, -5.5F, -7F, 9F, 11F, 14F),
                PartPose.offsetAndRotation(12F, -11F, -13F, 0.17453293F, 0F, 0.2443461F));
        PartDefinition mount_16 = body.addOrReplaceChild("mount_16", CubeListBuilder.create()
                .texOffs(430, 129).addBox(-5.5F, -3F, -8F, 11F, 6F, 16F),
                PartPose.offsetAndRotation(12.6F, -14.5F, -13F, 0.20943951F, 0F, 0.33161256F));
        PartDefinition mount_17 = body.addOrReplaceChild("mount_17", CubeListBuilder.create()
                .texOffs(325, 152).addBox(-2.5F, -3.5F, -6F, 5F, 7F, 12F),
                PartPose.offsetAndRotation(10.6F, -18F, -14F, 0.43633231F, 0F, 0.17453293F));
        PartDefinition mount_18 = body.addOrReplaceChild("mount_18", CubeListBuilder.create()
                .texOffs(491, 0).addBox(-2F, -6F, -2.5F, 4F, 12F, 5F),
                PartPose.offsetAndRotation(6F, -23F, -5F, -0.17453293F, 0F, 0.20943951F));
        PartDefinition mount_19 = body.addOrReplaceChild("mount_19", CubeListBuilder.create()
                .texOffs(184, 121).addBox(-8.5F, -3.5F, -6F, 17F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -16F, -16F, 0.15707963F, 0F, 0F));
        PartDefinition mount_20 = body.addOrReplaceChild("mount_20", CubeListBuilder.create()
                .texOffs(485, 21).addBox(-3F, -6.5F, -3F, 6F, 13F, 6F),
                PartPose.offsetAndRotation(0F, -22.5F, -16F, -0.17453293F, 0F, 0F));
        PartDefinition mount_21 = body.addOrReplaceChild("mount_21", CubeListBuilder.create()
                .texOffs(246, 103).addBox(-9F, -3.5F, -6F, 18F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -18F, -6F, 0.15707963F, 0F, 0F));
        PartDefinition mount_22 = body.addOrReplaceChild("mount_22", CubeListBuilder.create()
                .texOffs(287, 0).addBox(-3F, -11F, -3F, 6F, 22F, 6F),
                PartPose.offsetAndRotation(0F, -29F, -6F, -0.17453293F, 0F, 0F));
        PartDefinition mount_23 = body.addOrReplaceChild("mount_23", CubeListBuilder.create()
                .texOffs(388, 121).addBox(-8.5F, -3.5F, -6F, 17F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -17F, 5F, 0.15707963F, 0F, 0F));
        PartDefinition mount_24 = body.addOrReplaceChild("mount_24", CubeListBuilder.create()
                .texOffs(184, 0).addBox(-3F, -7.5F, -3F, 6F, 15F, 6F),
                PartPose.offsetAndRotation(0F, -24.5F, 5F, -0.17453293F, 0F, 0F));
        PartDefinition mount_25 = body.addOrReplaceChild("mount_25", CubeListBuilder.create()
                .texOffs(242, 122).addBox(-7.5F, -3.5F, -6F, 15F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -15F, 15F, 0.15707963F, 0F, 0F));
        PartDefinition mount_26 = body.addOrReplaceChild("mount_26", CubeListBuilder.create()
                .texOffs(0, 50).addBox(-3F, -6F, -3F, 6F, 12F, 6F),
                PartPose.offsetAndRotation(0F, -21F, 15F, -0.17453293F, 0F, 0F));
        PartDefinition mount_27 = body.addOrReplaceChild("mount_27", CubeListBuilder.create()
                .texOffs(333, 133).addBox(-6.5F, -3.5F, -6F, 13F, 7F, 12F),
                PartPose.offsetAndRotation(0F, -11F, 24F, 0.15707963F, 0F, 0F));
        PartDefinition mount_28 = body.addOrReplaceChild("mount_28", CubeListBuilder.create()
                .texOffs(196, 50).addBox(-3F, -4.5F, -3F, 6F, 9F, 6F),
                PartPose.offsetAndRotation(0F, -15.5F, 24F, -0.17453293F, 0F, 0F));
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(148, 50).addBox(-5.5F, -6.5F, -31F, 11F, 13F, 26F)
                .texOffs(306, 103).addBox(-2.4F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(119, 146).addBox(-6.5F, -8.3F, -21F, 13F, 5F, 10F)
                .texOffs(378, 26).addBox(-6F, -7.6F, -29.5F, 12F, 4F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.31415927F, 0F, 0F));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(230, 60).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(468, 129).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(39, 109).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(154, 152).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(287, 30).addBox(-5F, -2F, -24F, 10F, 4F, 8F)
                .texOffs(239, 144).addBox(-4.5F, 7.1F, -27F, 9F, 2F, 18F)
                .texOffs(0, 0).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F)
                .texOffs(0, 0).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.31415927F, 0F, 0F));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(116, 89).addBox(-5F, 0.4F, -28F, 10F, 4F, 30F)
                .texOffs(330, 105).addBox(-4.5F, -0.6F, -27F, 9F, 2F, 26F)
                .texOffs(56, 50).addBox(-4.5F, -5F, -7.5F, 9F, 7F, 9F)
                .texOffs(122, 84).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(448, 151).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(0, 0).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F)
                .texOffs(122, 84).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(448, 151).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(0, 0).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition gorget = neck.addOrReplaceChild("gorget", CubeListBuilder.create()
                .texOffs(438, 95).addBox(-4.5F, -5F, -12F, 9F, 8F, 26F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition torn = neck.addOrReplaceChild("torn", CubeListBuilder.create()
                .texOffs(281, 69).addBox(-0.4F, -4.5F, -11.5F, 6F, 7F, 21F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition collar = neck.addOrReplaceChild("collar", CubeListBuilder.create()
                .texOffs(0, 86).addBox(-7.5F, -8F, -6.5F, 15F, 16F, 13F),
                PartPose.offsetAndRotation(0F, 0F, -5F, 0F, 0F, 0F));
        PartDefinition mount_34 = collar.addOrReplaceChild("mount_34", CubeListBuilder.create()
                .texOffs(314, 55).addBox(-2.5F, -5.5F, -2.5F, 5F, 11F, 5F),
                PartPose.offsetAndRotation(0F, -12F, -2F, 0.52359878F, 0F, 0F));
        PartDefinition mount_37 = neck.addOrReplaceChild("mount_37", CubeListBuilder.create()
                .texOffs(36, 0).addBox(-1.5F, -3.5F, -1.5F, 3F, 7F, 3F),
                PartPose.offsetAndRotation(0F, -9F, -25F, 0.61086524F, 0F, 0F));
        PartDefinition mount_38 = neck.addOrReplaceChild("mount_38", CubeListBuilder.create()
                .texOffs(230, 60).addBox(-2F, -4.5F, -2F, 4F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition mount_41 = head.addOrReplaceChild("mount_41", CubeListBuilder.create()
                .texOffs(71, 146).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_49 = head.addOrReplaceChild("mount_49", CubeListBuilder.create()
                .texOffs(468, 142).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_50 = head.addOrReplaceChild("mount_50", CubeListBuilder.create()
                .texOffs(28, 153).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_55 = head.addOrReplaceChild("mount_55", CubeListBuilder.create()
                .texOffs(468, 142).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_56 = head.addOrReplaceChild("mount_56", CubeListBuilder.create()
                .texOffs(28, 153).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition neck2 = body.addOrReplaceChild("neck2", CubeListBuilder.create()
                .texOffs(148, 50).addBox(-5.5F, -6.5F, -31F, 11F, 13F, 26F)
                .texOffs(306, 103).addBox(-6.6F, -6F, -14F, 9F, 12F, 16F)
                .texOffs(119, 146).addBox(-6.5F, -8.3F, -21F, 13F, 5F, 10F)
                .texOffs(378, 26).addBox(-6F, -7.6F, -29.5F, 12F, 4F, 9F),
                PartPose.offsetAndRotation(0F, -14F, -18F, 0.31415927F, 0F, 0F));
        PartDefinition head2 = neck2.addOrReplaceChild("head2", CubeListBuilder.create()
                .texOffs(230, 60).addBox(-8.5F, -2.5F, -16.5F, 17F, 11F, 19F)
                .texOffs(419, 151).addBox(-7.5F, 1F, -20.5F, 15F, 6F, 7F)
                .texOffs(39, 109).addBox(-7.5F, -4.5F, -20.5F, 15F, 5F, 17F)
                .texOffs(154, 152).addBox(-5.5F, 4.35F, -29.3F, 11F, 4F, 11F)
                .texOffs(287, 30).addBox(-5F, -2F, -24F, 10F, 4F, 8F)
                .texOffs(239, 144).addBox(-4.5F, 7.1F, -27F, 9F, 2F, 18F)
                .texOffs(0, 0).addBox(-6.3F, 6.6F, -25.1F, 2F, 5F, 3F)
                .texOffs(0, 0).addBox(4.3F, 6.6F, -25.1F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 0F, -30F, -0.31415927F, 0F, 0F));
        PartDefinition jaw2 = head2.addOrReplaceChild("jaw2", CubeListBuilder.create()
                .texOffs(116, 89).addBox(-5F, 0.4F, -28F, 10F, 4F, 30F)
                .texOffs(330, 105).addBox(-4.5F, -0.6F, -27F, 9F, 2F, 26F)
                .texOffs(56, 50).addBox(-4.5F, -5F, -7.5F, 9F, 7F, 9F)
                .texOffs(122, 84).addBox(-8.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(448, 151).addBox(-6F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(0, 0).addBox(-5.2F, -0.4F, -28.8F, 2F, 5F, 3F)
                .texOffs(122, 84).addBox(5.9F, -3F, -6.5F, 3F, 7F, 9F)
                .texOffs(448, 151).addBox(4F, 0.7F, -25.5F, 2F, 3F, 15F)
                .texOffs(0, 0).addBox(3.2F, -0.4F, -28.8F, 2F, 5F, 3F),
                PartPose.offsetAndRotation(0F, 8F, 0F, 0F, 0F, 0F));
        PartDefinition torn2 = neck2.addOrReplaceChild("torn2", CubeListBuilder.create()
                .texOffs(281, 69).addBox(-5.6F, -4.5F, -11.5F, 6F, 7F, 21F),
                PartPose.offsetAndRotation(0F, 7F, -19F, 0F, 0F, 0F));
        PartDefinition mount_66 = neck2.addOrReplaceChild("mount_66", CubeListBuilder.create()
                .texOffs(230, 60).addBox(-2F, -4.5F, -2F, 4F, 9F, 4F),
                PartPose.offsetAndRotation(0F, -11F, -17F, 0.55850536F, 0F, 0F));
        PartDefinition mount_69 = head2.addOrReplaceChild("mount_69", CubeListBuilder.create()
                .texOffs(71, 146).addBox(-8F, -2.5F, -4F, 16F, 5F, 8F),
                PartPose.offsetAndRotation(0F, -3F, -3F, 0.20943951F, 0F, 0F));
        PartDefinition mount_77 = head2.addOrReplaceChild("mount_77", CubeListBuilder.create()
                .texOffs(468, 142).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(-7F, 0F, -16F, 0F, -0.20943951F, 0.20943951F));
        PartDefinition mount_78 = head2.addOrReplaceChild("mount_78", CubeListBuilder.create()
                .texOffs(28, 153).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(-8F, 4F, -7F, 0F, 0F, -0.15707963F));
        PartDefinition mount_83 = head2.addOrReplaceChild("mount_83", CubeListBuilder.create()
                .texOffs(184, 153).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(-9F, -4F, -10F, 0.62831853F, -0.29670597F, 0F));
        PartDefinition mount_84 = head2.addOrReplaceChild("mount_84", CubeListBuilder.create()
                .texOffs(482, 95).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(-11F, -9F, -1F, -0.13962634F, 0.13962634F, 0F));
        PartDefinition mount_85 = head2.addOrReplaceChild("mount_85", CubeListBuilder.create()
                .texOffs(0, 37).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(-9F, -10F, 6F, 0.45378561F, 0.48869219F, 0F));
        PartDefinition mount_86 = head2.addOrReplaceChild("mount_86", CubeListBuilder.create()
                .texOffs(468, 142).addBox(-3F, -2.5F, -8F, 6F, 5F, 16F),
                PartPose.offsetAndRotation(7F, 0F, -16F, 0F, 0.20943951F, -0.20943951F));
        PartDefinition mount_87 = head2.addOrReplaceChild("mount_87", CubeListBuilder.create()
                .texOffs(28, 153).addBox(-2F, -4F, -6F, 4F, 8F, 12F),
                PartPose.offsetAndRotation(8F, 4F, -7F, 0F, 0F, 0.15707963F));
        PartDefinition mount_92 = head2.addOrReplaceChild("mount_92", CubeListBuilder.create()
                .texOffs(184, 153).addBox(-2F, -2F, -7F, 4F, 4F, 14F),
                PartPose.offsetAndRotation(9F, -4F, -10F, 0.62831853F, 0.29670597F, 0F));
        PartDefinition mount_93 = head2.addOrReplaceChild("mount_93", CubeListBuilder.create()
                .texOffs(482, 95).addBox(-2F, -2F, -4.5F, 4F, 4F, 9F),
                PartPose.offsetAndRotation(11F, -9F, -1F, -0.13962634F, -0.13962634F, 0F));
        PartDefinition mount_94 = head2.addOrReplaceChild("mount_94", CubeListBuilder.create()
                .texOffs(0, 37).addBox(-1.5F, -1.5F, -4.5F, 3F, 3F, 9F),
                PartPose.offsetAndRotation(9F, -10F, 6F, 0.45378561F, -0.48869219F, 0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(196, 96).addBox(-6.5F, -6.5F, 1F, 13F, 13F, 12F)
                .texOffs(91, 123).addBox(-5.5F, -5.5F, 10F, 11F, 11F, 12F)
                .texOffs(215, 141).addBox(-4.5F, -4.5F, 19F, 9F, 9F, 12F),
                PartPose.offsetAndRotation(0F, -8F, 22F, -0.26179939F, 0F, 0F));
        PartDefinition tail_tip = tail.addOrReplaceChild("tail_tip", CubeListBuilder.create()
                .texOffs(0, 142).addBox(-4F, -4F, -3F, 8F, 8F, 12F)
                .texOffs(131, 50).addBox(-5F, -5F, 4.5F, 10F, 10F, 5F)
                .texOffs(35, 131).addBox(-5.5F, -5.5F, 7.5F, 11F, 11F, 11F)
                .texOffs(177, 140).addBox(-9.5F, -3F, 9.8F, 19F, 6F, 6F)
                .texOffs(119, 0).addBox(-3F, -9.5F, 10F, 6F, 19F, 6F)
                .texOffs(43, 86).addBox(-3.5F, -3.5F, 15F, 7F, 7F, 6F),
                PartPose.offsetAndRotation(0F, 0F, 30F, -0.05235988F, 0F, 0F));
        PartDefinition mount_96 = tail.addOrReplaceChild("mount_96", CubeListBuilder.create()
                .texOffs(24, 37).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -6.5F, 7F, -0.27925268F, 0F, 0F));
        PartDefinition mount_98 = tail.addOrReplaceChild("mount_98", CubeListBuilder.create()
                .texOffs(196, 65).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -5.5F, 16F, -0.27925268F, 0F, 0F));
        PartDefinition mount_100 = tail.addOrReplaceChild("mount_100", CubeListBuilder.create()
                .texOffs(314, 71).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -4.5F, 25F, -0.27925268F, 0F, 0F));
        PartDefinition mount_102 = tail_tip.addOrReplaceChild("mount_102", CubeListBuilder.create()
                .texOffs(466, 79).addBox(-2F, -2.5F, -3F, 4F, 5F, 6F),
                PartPose.offsetAndRotation(0F, -4F, 3F, -0.27925268F, 0F, 0F));
        PartDefinition wing_left = body.addOrReplaceChild("wing_left", CubeListBuilder.create()
                .texOffs(346, 45).addBox(-2F, -3F, -3F, 50F, 6F, 6F)
                .texOffs(60, 159).addBox(42F, -4F, -4F, 8F, 8F, 8F)
                .texOffs(365, 140).addBox(-0.5F, -2.3F, -2F, 9F, 4F, 18F)
                .texOffs(58, 84).addBox(2.5F, -0.6F, 0.31176471F, 20F, 1F, 24F)
                .texOffs(287, 0).addBox(21.82352941F, -0.5F, 0.14705882F, 24F, 1F, 43F),
                PartPose.offsetAndRotation(11F, -19F, -8F, -1.20427718F, -0.75049158F, -0.45378561F));
        PartDefinition wing_left_tip = wing_left.addOrReplaceChild("wing_left_tip", CubeListBuilder.create()
                .texOffs(0, 0).addBox(0.29117647F, -0.65F, -0.01176471F, 35F, 1F, 49F)
                .texOffs(282, 44).addBox(-2.5F, -2.5F, -2.64705882F, 5F, 5F, 54F),
                PartPose.offsetAndRotation(46F, 0F, 0F, 0.05235988F, -0.54105207F, -0.38397244F));
        PartDefinition mount_114 = wing_left_tip.addOrReplaceChild("mount_114", CubeListBuilder.create()
                .texOffs(230, 50).addBox(-19.5F, -2.5F, -2.5F, 39F, 5F, 5F),
                PartPose.offsetAndRotation(17.58823529F, -0.2F, 6.76470588F, 0F, -0.38397244F, 0F));
        PartDefinition mount_115 = wing_left.addOrReplaceChild("mount_115", CubeListBuilder.create()
                .texOffs(412, 45).addBox(-2F, -2F, -23F, 4F, 4F, 46F),
                PartPose.offsetAndRotation(40.58823529F, 0.3F, 21.64705882F, 0F, 0.20943951F, 0F));
        PartDefinition mount_117 = wing_left_tip.addOrReplaceChild("mount_117", CubeListBuilder.create()
                .texOffs(180, 50).addBox(-2F, -2F, -21F, 4F, 4F, 42F),
                PartPose.offsetAndRotation(14.88235294F, 0F, 16.23529412F, 0F, 0.76794487F, 0F));
        PartDefinition leg_front_left = body.addOrReplaceChild("leg_front_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_left = leg_front_left.addOrReplaceChild("shin_front_left", CubeListBuilder.create()
                .texOffs(283, 131).addBox(-5F, 11F, -15.65F, 12F, 8F, 13F)
                .texOffs(154, 58).addBox(-4.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-4.4F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(-0.5F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-0.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(3.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(3.4F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(6F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_118 = leg_front_left.addOrReplaceChild("mount_118", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(3.5F, 6F, 0F, -0.27925268F, 0F, -0.33161256F));
        PartDefinition mount_119 = leg_front_left.addOrReplaceChild("mount_119", CubeListBuilder.create()
                .texOffs(137, 123).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(6F, 14F, -5F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_120 = shin_front_left.addOrReplaceChild("mount_120", CubeListBuilder.create()
                .texOffs(378, 0).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_121 = shin_front_left.addOrReplaceChild("mount_121", CubeListBuilder.create()
                .texOffs(92, 159).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_left = body.addOrReplaceChild("leg_back_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_left = leg_back_left.addOrReplaceChild("shin_back_left", CubeListBuilder.create()
                .texOffs(283, 131).addBox(-5F, 11F, -1.65F, 12F, 8F, 13F)
                .texOffs(154, 58).addBox(-4.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-4.4F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(-0.5F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-0.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(3.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(3.4F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(5F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_129 = leg_back_left.addOrReplaceChild("mount_129", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(2.5F, 6F, 0F, -0.15707963F, 0F, -0.33161256F));
        PartDefinition mount_130 = leg_back_left.addOrReplaceChild("mount_130", CubeListBuilder.create()
                .texOffs(137, 123).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(5F, 14F, -2F, -0.33161256F, 0F, -0.2268928F));
        PartDefinition mount_131 = leg_back_left.addOrReplaceChild("mount_131", CubeListBuilder.create()
                .texOffs(293, 152).addBox(-3F, -5F, -5F, 6F, 10F, 10F),
                PartPose.offsetAndRotation(4F, 1F, 1F, 0.52359878F, 0F, 0.41887902F));
        PartDefinition mount_132 = shin_back_left.addOrReplaceChild("mount_132", CubeListBuilder.create()
                .texOffs(378, 0).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_133 = shin_back_left.addOrReplaceChild("mount_133", CubeListBuilder.create()
                .texOffs(126, 161).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(1F, 7F, 5F, -0.34906585F, 0F, 0F));
        PartDefinition wing_right = body.addOrReplaceChild("wing_right", CubeListBuilder.create()
                .texOffs(346, 45).addBox(-48F, -3F, -3F, 50F, 6F, 6F)
                .texOffs(60, 159).addBox(-50F, -4F, -4F, 8F, 8F, 8F)
                .texOffs(365, 140).addBox(-8.5F, -2.3F, -2F, 9F, 4F, 18F)
                .texOffs(376, 95).addBox(-22.5F, -0.6F, 0.31176471F, 20F, 1F, 24F)
                .texOffs(378, 1).addBox(-45.82352941F, -0.5F, 0.14705882F, 24F, 1F, 43F),
                PartPose.offsetAndRotation(-11F, -19F, -8F, -1.20427718F, 0.75049158F, 0.45378561F));
        PartDefinition wing_right_tip = wing_right.addOrReplaceChild("wing_right_tip", CubeListBuilder.create()
                .texOffs(168, 0).addBox(-35.29117647F, -0.65F, -0.01176471F, 35F, 1F, 49F)
                .texOffs(282, 44).addBox(-2.5F, -2.5F, -2.64705882F, 5F, 5F, 54F),
                PartPose.offsetAndRotation(-46F, 0F, 0F, 0.05235988F, 0.54105207F, 0.38397244F));
        PartDefinition mount_147 = wing_right_tip.addOrReplaceChild("mount_147", CubeListBuilder.create()
                .texOffs(230, 50).addBox(-19.5F, -2.5F, -2.5F, 39F, 5F, 5F),
                PartPose.offsetAndRotation(-17.58823529F, -0.2F, 6.76470588F, 0F, 0.38397244F, 0F));
        PartDefinition mount_148 = wing_right.addOrReplaceChild("mount_148", CubeListBuilder.create()
                .texOffs(412, 45).addBox(-2F, -2F, -23F, 4F, 4F, 46F),
                PartPose.offsetAndRotation(-40.58823529F, 0.3F, 21.64705882F, 0F, -0.20943951F, 0F));
        PartDefinition mount_150 = wing_right_tip.addOrReplaceChild("mount_150", CubeListBuilder.create()
                .texOffs(180, 50).addBox(-2F, -2F, -21F, 4F, 4F, 42F),
                PartPose.offsetAndRotation(-14.88235294F, 0F, 16.23529412F, 0F, -0.76794487F, 0F));
        PartDefinition leg_front_right = body.addOrReplaceChild("leg_front_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-9F, 0F, -12F, 0F, 0F, 0F));
        PartDefinition shin_front_right = leg_front_right.addOrReplaceChild("shin_front_right", CubeListBuilder.create()
                .texOffs(283, 131).addBox(-7F, 11F, -15.65F, 12F, 8F, 13F)
                .texOffs(154, 58).addBox(-6.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-6.4F, 14F, -22.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(-2.5F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-2.5F, 14F, -23.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(1.3F, 10.3F, -17.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(1.4F, 14F, -22.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-6F, 17F, -5F, 0F, 0F, 0F));
        PartDefinition mount_151 = leg_front_right.addOrReplaceChild("mount_151", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(-3.5F, 6F, 0F, -0.27925268F, 0F, 0.33161256F));
        PartDefinition mount_152 = leg_front_right.addOrReplaceChild("mount_152", CubeListBuilder.create()
                .texOffs(137, 123).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(-6F, 14F, -5F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_153 = shin_front_right.addOrReplaceChild("mount_153", CubeListBuilder.create()
                .texOffs(378, 0).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, -3.5F, -0.45378561F, 0F, 0F));
        PartDefinition mount_154 = shin_front_right.addOrReplaceChild("mount_154", CubeListBuilder.create()
                .texOffs(92, 159).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, -9F, -0.34906585F, 0F, 0F));
        PartDefinition leg_back_right = body.addOrReplaceChild("leg_back_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-10F, 0F, 16F, 0F, 0F, 0F));
        PartDefinition shin_back_right = leg_back_right.addOrReplaceChild("shin_back_right", CubeListBuilder.create()
                .texOffs(283, 131).addBox(-7F, 11F, -1.65F, 12F, 8F, 13F)
                .texOffs(154, 58).addBox(-6.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-6.4F, 14F, -8.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(-2.5F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(-2.5F, 14F, -9.8F, 3F, 5F, 7F)
                .texOffs(154, 58).addBox(1.3F, 10.3F, -3.7F, 3F, 7F, 7F)
                .texOffs(486, 79).addBox(1.4F, 14F, -8.8F, 3F, 5F, 7F),
                PartPose.offsetAndRotation(-5F, 17F, -2F, 0F, 0F, 0F));
        PartDefinition mount_162 = leg_back_right.addOrReplaceChild("mount_162", CubeListBuilder.create()
                .texOffs(466, 45).addBox(-5F, -11F, -6F, 10F, 22F, 12F),
                PartPose.offsetAndRotation(-2.5F, 6F, 0F, -0.15707963F, 0F, 0.33161256F));
        PartDefinition mount_163 = leg_back_right.addOrReplaceChild("mount_163", CubeListBuilder.create()
                .texOffs(137, 123).addBox(-5.5F, -5.5F, -6F, 11F, 11F, 12F),
                PartPose.offsetAndRotation(-5F, 14F, -2F, -0.33161256F, 0F, 0.2268928F));
        PartDefinition mount_164 = leg_back_right.addOrReplaceChild("mount_164", CubeListBuilder.create()
                .texOffs(293, 152).addBox(-3F, -5F, -5F, 6F, 10F, 10F),
                PartPose.offsetAndRotation(-4F, 1F, 1F, 0.52359878F, 0F, -0.41887902F));
        PartDefinition mount_165 = shin_back_right.addOrReplaceChild("mount_165", CubeListBuilder.create()
                .texOffs(378, 0).addBox(-4F, -9F, -4F, 8F, 18F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, 3.5F, 0.45378561F, 0F, 0F));
        PartDefinition mount_166 = shin_back_right.addOrReplaceChild("mount_166", CubeListBuilder.create()
                .texOffs(126, 161).addBox(-4.5F, -3.5F, -4F, 9F, 7F, 8F),
                PartPose.offsetAndRotation(-1F, 7F, 5F, -0.34906585F, 0F, 0F));
        return LayerDefinition.create(mesh, 512, 512);
    }
}
