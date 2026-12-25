// gen_siege_giant.py 자동 생성
package com.mayhem.client.raid;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

final class SiegeGiantGeometry {
    static final java.util.Map<String, Integer> STAGES = java.util.Map.ofEntries(
        java.util.Map.entry("hips/torso/arch", 3),
        java.util.Map.entry("hips/torso/gate/straight", 1),
        java.util.Map.entry("hips/torso/gate/bent", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_0_0", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_0_1", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_1_0", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_1_1", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_2_0", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_2_1", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_3_0", 2),
        java.util.Map.entry("hips/torso/gate/bent/bar_3_1", 2),
        java.util.Map.entry("hips/torso/gate/torn", 4),
        java.util.Map.entry("hips/torso/core", 4),
        java.util.Map.entry("hips/torso/left_arm/tower_top", 1),
        java.util.Map.entry("hips/torso/left_arm/tower_stump", 6),
        java.util.Map.entry("hips/torso/right_arm/right_forearm/whole_band", 1),
        java.util.Map.entry("hips/torso/right_arm/right_forearm/split_band", 6),
        java.util.Map.entry("hips/torso/right_arm/right_forearm/split_band/flap", 6),
        java.util.Map.entry("hips/torso/right_arm/right_arm_shell", 6),
        java.util.Map.entry("hips/torso/torso_shell", 6),
        java.util.Map.entry("hips/torso/left_arm/left_arm_shell", 6),
        java.util.Map.entry("debris_1", 4),
        java.util.Map.entry("debris_2", 4),
        java.util.Map.entry("debris_3", 4),
        java.util.Map.entry("debris_4", 4));

    static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition hips = root.addOrReplaceChild("hips", CubeListBuilder.create()
                .texOffs(170, 0).addBox(-11F, -3F, -7F, 22F, 9F, 14F)
                .texOffs(179, 231).addBox(-9F, -2F, -10F, 18F, 6F, 11F),
                PartPose.offsetAndRotation(0F, -8F, 0F, 0F, 0F, 0F));
        PartDefinition torso = hips.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-16F, -42F, -2F, 32F, 32F, 15F)
                .texOffs(126, 164).addBox(-14F, -11.998F, 0F, 28F, 14F, 11F)
                .texOffs(94, 0).addBox(-12F, -29.998F, -12F, 24F, 33F, 14F)
                .texOffs(154, 63).addBox(-19F, -44F, -13F, 14F, 22F, 18F)
                .texOffs(225, 110).addBox(-15.998F, -21F, -12.5F, 4F, 20F, 10F)
                .texOffs(126, 87).addBox(-7F, -32F, -14.998F, 4F, 5F, 5F)
                .texOffs(186, 171).addBox(5F, -41F, -12.998F, 14F, 22F, 18F)
                .texOffs(225, 110).addBox(12.002F, -20.998F, -12.498F, 4F, 20F, 10F)
                .texOffs(126, 87).addBox(3F, -31.998F, -14.996F, 4F, 5F, 5F)
                .texOffs(129, 243).addBox(-10.998F, -0.996F, -14F, 22F, 4F, 5F)
                .texOffs(228, 6).addBox(4.9F, -29F, 12.6F, 3F, 5F, 2F)
                .texOffs(0, 7).addBox(-8.2F, -24F, 12.3F, 3F, 5F, 3F)
                .texOffs(228, 6).addBox(4.2F, -12F, 10.4F, 3F, 5F, 2F),
                PartPose.offsetAndRotation(0F, -5F, 0F, 0.08726646F, 0F, 0F));
        PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(216, 23).addBox(-4F, -8F, -4.5F, 8F, 9F, 10F)
                .texOffs(66, 47).addBox(-4.5F, -10F, -6F, 9F, 4F, 11F),
                PartPose.offsetAndRotation(0F, -30F, -10F, -0.08726646F, 0F, 0F));
        PartDefinition arch = torso.addOrReplaceChild("arch", CubeListBuilder.create()
                .texOffs(106, 146).addBox(-13F, -1.998F, -1.994F, 26F, 4F, 6F)
                .texOffs(0, 0).addBox(-13.5F, 1F, -2.2F, 3F, 3F, 4F)
                .texOffs(0, 0).addBox(-5.5F, 1.002F, -2.198F, 3F, 3F, 4F)
                .texOffs(0, 0).addBox(2.5F, 1.004F, -2.196F, 3F, 3F, 4F)
                .texOffs(0, 0).addBox(10.5F, 1.006F, -2.194F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(0F, -27F, -14F, 0F, 0F, 0F));
        PartDefinition gate = torso.addOrReplaceChild("gate", CubeListBuilder.create(),
                PartPose.offsetAndRotation(11F, -21F, -16F, 0F, 0F, 0F));
        PartDefinition straight = gate.addOrReplaceChild("straight", CubeListBuilder.create()
                .texOffs(144, 211).addBox(-21F, -0.994F, 1.55F, 20F, 21F, 3F)
                .texOffs(106, 156).addBox(-22.996F, -1.992F, -0.998F, 24F, 3F, 3F)
                .texOffs(106, 156).addBox(-22.994F, 17.008F, -0.996F, 24F, 3F, 3F)
                .texOffs(0, 47).addBox(-21.996F, 0.004F, -0.6F, 2F, 18F, 2F)
                .texOffs(0, 47).addBox(-1.996F, 0.006F, -0.598F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-17.998F, 0.008F, -0.4F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-13.998F, 0.01F, -0.398F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-9.998F, 0.012F, -0.396F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-5.998F, 0.014F, -0.394F, 2F, 18F, 2F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition bent = gate.addOrReplaceChild("bent", CubeListBuilder.create()
                .texOffs(144, 211).addBox(-20.998F, -0.99F, 1.552F, 20F, 21F, 3F)
                .texOffs(106, 156).addBox(-22.992F, -1.99F, -0.994F, 24F, 3F, 3F)
                .texOffs(106, 156).addBox(-22.99F, 17.012F, -0.992F, 24F, 3F, 3F)
                .texOffs(0, 47).addBox(-21.994F, 0.016F, -0.596F, 2F, 18F, 2F)
                .texOffs(0, 47).addBox(-1.994F, 0.018F, -0.594F, 2F, 18F, 2F),
                PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0F));
        PartDefinition bar_0_0 = bent.addOrReplaceChild("bar_0_0", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-2F, -9.996F, -0.392F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-17F, 9F, 0F, 0F, 0F, 0.19198622F));
        PartDefinition bar_0_1 = bent.addOrReplaceChild("bar_0_1", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-1.998F, -1F, -0.39F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-17F, 9F, 0F, 0F, 0F, -0.19198622F));
        PartDefinition bar_1_0 = bent.addOrReplaceChild("bar_1_0", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-1.998F, -9.992F, -0.388F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-13F, 9F, 0F, 0F, 0F, 0.15707963F));
        PartDefinition bar_1_1 = bent.addOrReplaceChild("bar_1_1", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-1.996F, -0.998F, -0.386F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-13F, 9F, 0F, 0F, 0F, -0.15707963F));
        PartDefinition bar_2_0 = bent.addOrReplaceChild("bar_2_0", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-2F, -9.988F, -0.384F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-9F, 9F, 0F, 0F, 0F, 0.12217305F));
        PartDefinition bar_2_1 = bent.addOrReplaceChild("bar_2_1", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-1.998F, -0.98F, -0.382F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-9F, 9F, 0F, 0F, 0F, -0.12217305F));
        PartDefinition bar_3_0 = bent.addOrReplaceChild("bar_3_0", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-1.998F, -9.986F, -0.38F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-5F, 9F, 0F, 0F, 0F, 0.08726646F));
        PartDefinition bar_3_1 = bent.addOrReplaceChild("bar_3_1", CubeListBuilder.create()
                .texOffs(248, 18).addBox(-1.996F, -0.978F, -0.378F, 2F, 10F, 2F),
                PartPose.offsetAndRotation(-5F, 9F, 0F, 0F, 0F, -0.08726646F));
        PartDefinition torn = gate.addOrReplaceChild("torn", CubeListBuilder.create()
                .texOffs(106, 156).addBox(-22.988F, -1.988F, -0.99F, 24F, 3F, 3F)
                .texOffs(106, 156).addBox(-22.986F, 17.014F, -0.988F, 24F, 3F, 3F)
                .texOffs(0, 47).addBox(-21.992F, 0.024F, -0.592F, 2F, 18F, 2F)
                .texOffs(0, 47).addBox(-1.992F, 0.026F, -0.59F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-17.996F, 0.028F, -0.376F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-13.996F, 0.03F, -0.374F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-9.996F, 0.032F, -0.372F, 2F, 18F, 2F)
                .texOffs(242, 0).addBox(-5.996F, 0.034F, -0.37F, 2F, 18F, 2F),
                PartPose.offsetAndRotation(0F, 0F, 0F, -0.10471976F, -2.0943951F, 0.19198622F));
        PartDefinition core = torso.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(94, 208).addBox(-7F, -7F, -5F, 14F, 14F, 11F)
                .texOffs(52, 226).addBox(-5F, -9F, -3F, 10F, 18F, 8F)
                .texOffs(200, 63).addBox(-9F, -5F, -3.5F, 18F, 10F, 8F)
                .texOffs(240, 42).addBox(-11.5F, -5F, -2.8F, 3F, 11F, 5F)
                .texOffs(226, 81).addBox(-11F, -8F, -2.9F, 6F, 4F, 6F)
                .texOffs(226, 81).addBox(-11F, 5F, -2.9F, 6F, 4F, 6F)
                .texOffs(240, 42).addBox(8.5F, -5F, -2.8F, 3F, 11F, 5F)
                .texOffs(226, 81).addBox(5F, -8F, -2.9F, 6F, 4F, 6F)
                .texOffs(226, 81).addBox(5F, 5F, -2.9F, 6F, 4F, 6F)
                .texOffs(50, 84).addBox(-6F, 8F, -1.6F, 12F, 3F, 5F)
                .texOffs(226, 81).addBox(-4F, -11F, -2.1F, 6F, 4F, 6F),
                PartPose.offsetAndRotation(0F, -12F, -14F, 0F, 0F, 0F));
        PartDefinition left_arm = torso.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(0, 134).addBox(-5F, -3F, -6F, 15F, 24F, 12F)
                .texOffs(171, 126).addBox(-2F, -4.998F, -9.992F, 17F, 18F, 20F),
                PartPose.offsetAndRotation(20F, -30F, 0F, -0.15707963F, 0F, -0.20943951F));
        PartDefinition tower_top = left_arm.addOrReplaceChild("tower_top", CubeListBuilder.create()
                .texOffs(0, 170).addBox(-7.998F, -13.996F, -6.998F, 15F, 16F, 14F)
                .texOffs(122, 189).addBox(-8.5F, -17F, -7.5F, 16F, 4F, 15F)
                .texOffs(166, 110).addBox(-6.998F, -17.2F, -5.998F, 13F, 1F, 12F)
                .texOffs(154, 73).addBox(-9F, -19F, -7.998F, 4F, 4F, 4F)
                .texOffs(226, 91).addBox(3F, -19.998F, -7.996F, 4F, 5F, 4F)
                .texOffs(154, 63).addBox(-8.998F, -20.996F, 4F, 4F, 6F, 4F)
                .texOffs(154, 73).addBox(3.004F, -18.994F, 4.002F, 4F, 4F, 4F)
                .texOffs(154, 63).addBox(-8.996F, -20.992F, -1.998F, 4F, 6F, 4F),
                PartPose.offsetAndRotation(6F, -4F, 0F, 0.06981317F, 0F, 0.20943951F));
        PartDefinition tower_stump = left_arm.addOrReplaceChild("tower_stump", CubeListBuilder.create()
                .texOffs(190, 211).addBox(-7.994F, -5.994F, -5.996F, 15F, 8F, 12F)
                .texOffs(88, 233).addBox(-6.996F, -6.8F, -4.996F, 13F, 1F, 10F)
                .texOffs(8, 47).addBox(-7.992F, -9.998F, -7.994F, 3F, 6F, 3F)
                .texOffs(8, 47).addBox(4.008F, -9.996F, -7.992F, 3F, 6F, 3F)
                .texOffs(8, 47).addBox(-7.99F, -11F, 5.006F, 3F, 6F, 3F)
                .texOffs(8, 47).addBox(4.01F, -10.998F, 5.008F, 3F, 6F, 3F)
                .texOffs(8, 47).addBox(-2F, -10.996F, 5.01F, 3F, 6F, 3F)
                .texOffs(8, 47).addBox(4.012F, -9.994F, -1.996F, 3F, 6F, 3F)
                .texOffs(8, 47).addBox(-7.988F, -9.992F, -1.994F, 3F, 6F, 3F),
                PartPose.offsetAndRotation(6F, -4F, 0F, 0.06981317F, 0F, 0.20943951F));
        PartDefinition left_forearm = left_arm.addOrReplaceChild("left_forearm", CubeListBuilder.create()
                .texOffs(46, 207).addBox(-5.994F, -2.998F, -5.994F, 12F, 7F, 12F)
                .texOffs(88, 47).addBox(-6.986F, 2.002F, -8.998F, 15F, 22F, 18F),
                PartPose.offsetAndRotation(5F, 19F, 0F, -0.13962634F, 0F, 0.03490659F));
        PartDefinition right_arm = torso.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(0, 200).addBox(-5.998F, -3.996F, -4.988F, 13F, 11F, 10F)
                .texOffs(146, 23).addBox(-18.996F, -18F, -11.998F, 23F, 16F, 24F)
                .texOffs(121, 103).addBox(-19.3F, -18.998F, -12.192F, 10F, 18F, 25F)
                .texOffs(0, 84).addBox(-15.5F, -10.9F, -7.988F, 17F, 34F, 16F)
                .texOffs(66, 87).addBox(-17F, 10.002F, -9.99F, 20F, 7F, 20F),
                PartPose.offsetAndRotation(-20F, -32F, 0F, -0.38397244F, 0F, 0.2443461F));
        PartDefinition right_forearm = right_arm.addOrReplaceChild("right_forearm", CubeListBuilder.create()
                .texOffs(0, 84).addBox(-8.498F, 0.05F, -7.986F, 17F, 34F, 16F),
                PartPose.offsetAndRotation(-7F, 23F, 0F, 0F, 0F, 0F));
        PartDefinition whole_band = right_forearm.addOrReplaceChild("whole_band", CubeListBuilder.create()
                .texOffs(66, 87).addBox(-9.998F, -3.984F, -9.988F, 20F, 7F, 20F),
                PartPose.offsetAndRotation(0F, 12F, 0F, 0F, 0F, 0F));
        PartDefinition split_band = right_forearm.addOrReplaceChild("split_band", CubeListBuilder.create()
                .texOffs(198, 83).addBox(-9.996F, -3.982F, -9.986F, 4F, 7F, 20F)
                .texOffs(98, 114).addBox(-9F, -3.98F, 8.004F, 18F, 7F, 3F)
                .texOffs(198, 83).addBox(7.006F, -3.978F, -8.994F, 4F, 7F, 20F),
                PartPose.offsetAndRotation(0F, 12F, 0F, 0F, 0F, 0F));
        PartDefinition flap = split_band.addOrReplaceChild("flap", CubeListBuilder.create()
                .texOffs(98, 114).addBox(-15F, -3F, -1.99F, 18F, 7F, 3F),
                PartPose.offsetAndRotation(9F, 0F, -9F, 0F, 0F, 0.34906585F));
        PartDefinition ram_head = right_forearm.addOrReplaceChild("ram_head", CubeListBuilder.create()
                .texOffs(0, 47).addBox(-10.992F, 0F, -10.998F, 22F, 15F, 22F)
                .texOffs(174, 0).addBox(-8F, 3F, -11.984F, 3F, 3F, 2F)
                .texOffs(174, 0).addBox(-7.998F, 10F, -11.982F, 3F, 3F, 2F)
                .texOffs(174, 0).addBox(5.002F, 3.002F, -11.98F, 3F, 3F, 2F)
                .texOffs(174, 0).addBox(5.004F, 10.002F, -11.978F, 3F, 3F, 2F),
                PartPose.offsetAndRotation(0F, 32F, 0F, 0.12217305F, 0F, -0.17453293F));
        PartDefinition left_leg = root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(54, 142).addBox(-7.994F, -3F, -9.976F, 16F, 14F, 20F)
                .texOffs(0, 221).addBox(-5.984F, 9F, -6.996F, 12F, 6F, 14F),
                PartPose.offsetAndRotation(12F, -6F, 0F, 0F, 0F, -0.17453293F));
        PartDefinition left_shin = left_leg.addOrReplaceChild("left_shin", CubeListBuilder.create()
                .texOffs(58, 176).addBox(-6.992F, 1.004F, -8.996F, 14F, 13F, 18F)
                .texOffs(44, 114).addBox(-7.992F, 12.18F, -11.996F, 16F, 6F, 22F),
                PartPose.offsetAndRotation(0F, 12F, 0F, 0F, 0F, 0.17453293F));
        PartDefinition right_leg = root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(54, 142).addBox(-7.992F, -2.998F, -9.974F, 16F, 14F, 20F)
                .texOffs(0, 221).addBox(-5.996F, 9.002F, -6.994F, 12F, 6F, 14F),
                PartPose.offsetAndRotation(-12F, -6F, 0F, 0F, 0F, 0.17453293F));
        PartDefinition right_shin = right_leg.addOrReplaceChild("right_shin", CubeListBuilder.create()
                .texOffs(58, 176).addBox(-6.992F, 1.006F, -8.992F, 14F, 13F, 18F)
                .texOffs(44, 114).addBox(-7.99F, 12.182F, -11.994F, 16F, 6F, 22F),
                PartPose.offsetAndRotation(0F, 12F, 0F, 0F, 0F, -0.17453293F));
        PartDefinition right_arm_shell = right_arm.addOrReplaceChild("right_arm_shell", CubeListBuilder.create()
                .texOffs(66, 62).addBox(-8.998F, -10.998F, -12.972F, 6F, 4F, 3F)
                .texOffs(66, 62).addBox(1F, -3.994F, -12.97F, 6F, 4F, 3F),
                PartPose.offsetAndRotation(-7F, -7F, 0F, 0F, 0F, 0F));
        PartDefinition torso_shell = torso.addOrReplaceChild("torso_shell", CubeListBuilder.create()
                .texOffs(66, 62).addBox(8.002F, -18.998F, -13.986F, 6F, 4F, 3F)
                .texOffs(66, 62).addBox(-13.996F, -6.994F, -14.992F, 6F, 4F, 3F)
                .texOffs(66, 62).addBox(-11.984F, 18.002F, -13.984F, 6F, 4F, 3F)
                .texOffs(66, 62).addBox(4.01F, 5.004F, 11.008F, 6F, 4F, 3F),
                PartPose.offsetAndRotation(0F, -22F, 0F, 0F, 0F, 0F));
        PartDefinition left_arm_shell = left_arm.addOrReplaceChild("left_arm_shell", CubeListBuilder.create()
                .texOffs(66, 62).addBox(2.016F, -4.996F, -10.982F, 6F, 4F, 3F),
                PartPose.offsetAndRotation(5F, 1F, 0F, 0F, 0F, 0F));
        PartDefinition debris_1 = root.addOrReplaceChild("debris_1", CubeListBuilder.create()
                .texOffs(156, 0).addBox(-2.982F, -3F, -2.992F, 6F, 6F, 6F),
                PartPose.offsetAndRotation(-9F, -70F, 4F, 0F, 0.2268928F, 0F));
        PartDefinition debris_2 = root.addOrReplaceChild("debris_2", CubeListBuilder.create()
                .texOffs(0, 84).addBox(-1.992F, -1.996F, -1.984F, 4F, 4F, 4F),
                PartPose.offsetAndRotation(5F, -65F, -6F, 0F, 0.45378561F, 0F));
        PartDefinition debris_3 = root.addOrReplaceChild("debris_3", CubeListBuilder.create()
                .texOffs(79, 0).addBox(-3.5F, -3.5F, -3.5F, 7F, 7F, 7F),
                PartPose.offsetAndRotation(34F, -65F, 6F, 0F, 0.68067841F, 0F));
        PartDefinition debris_4 = root.addOrReplaceChild("debris_4", CubeListBuilder.create()
                .texOffs(228, 0).addBox(-1.5F, -1.5F, -1.5F, 3F, 3F, 3F),
                PartPose.offsetAndRotation(43F, -54F, -5F, 0F, 0.90757121F, 0F));
        return LayerDefinition.create(mesh, 256, 256);
    }
}
