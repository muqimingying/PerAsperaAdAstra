package com.perasperaadastra;

import java.util.List;

/**
 * 唱片清单（由 tools/setup-real-discs.ps1 自动生成，勿手改）。
 * <p>
 * 时长取自音频文件的真实长度，必须一致，否则音乐会被提前掐断或空转。
 * 音频文件位于 {@code assets/perasperaadastra/sounds/<id>.ogg}。
 */
public record Disc(String id, String title, String artist, float seconds) {

    public static final List<Disc> ALL = List.of(
            new Disc("disc_01", "A Rusty Dream (from Cyberpunk Edgerunners 2)", "DOUDOU", 301.5F),
            new Disc("disc_02", "Even in the Dark（电影《匿杀》插曲）", "DOUDOU", 250.12F),
            new Disc("disc_03", "Fearless （Live in 昆明 20231210）", "DOUDOU", 411.25F),
            new Disc("disc_04", "像乌鸦一样飞起来", "DOUDOU", 107.73F),
            new Disc("disc_05", "兰若度母（Live in 昆明 20231210）", "DOUDOU", 397.39F),
            new Disc("disc_06", "到天亮（电影《匿杀》插曲）", "DOUDOU", 177.57F),
            new Disc("disc_07", "南三环东路 (Live in 昆明 20231210)", "DOUDOU", 456.78F),
            new Disc("disc_08", "南三环东路", "DOUDOU", 376.09F),
            new Disc("disc_09", "可你听见了", "DOUDOU", 461.5F),
            new Disc("disc_10", "嗵嗵", "DOUDOU", 263.93F),
            new Disc("disc_11", "嗵嗵（重制版）", "DOUDOU", 263.38F),
            new Disc("disc_12", "如何（Live in 昆明 20231210）", "DOUDOU", 354.75F),
            new Disc("disc_13", "小小的眼泪", "DOUDOU", 287.51F),
            new Disc("disc_14", "小红舞鞋（电影《匿杀》片尾曲）", "DOUDOU", 207.62F),
            new Disc("disc_15", "心静自然凉（Live in 昆明 20231210）", "DOUDOU", 342.51F),
            new Disc("disc_16", "忘记了也没关系", "DOUDOU", 247.85F),
            new Disc("disc_17", "我们总会找到这里", "DOUDOU", 296.19F),
            new Disc("disc_18", "我却没能救她", "DOUDOU", 66.5F),
            new Disc("disc_19", "我用什么把你留住（Live in 南京 20240104）", "DOUDOU", 340.25F),
            new Disc("disc_20", "拂过沙的光", "DOUDOU", 241.69F),
            new Disc("disc_21", "春夏秋冬（Live in 昆明 20231210）", "DOUDOU", 362.13F),
            new Disc("disc_22", "春暖花开去见你（Live in 昆明 20231210）", "DOUDOU", 350.72F),
            new Disc("disc_23", "最终观测", "DOUDOU", 330.52F),
            new Disc("disc_24", "最终观测（Live in 昆明 20231210）", "DOUDOU", 366.55F),
            new Disc("disc_25", "最终观测（纯音乐版）", "DOUDOU", 330.52F),
            new Disc("disc_26", "没咯（Live in 昆明 20231210）", "DOUDOU", 400.62F),
            new Disc("disc_27", "火车的终点", "DOUDOU", 109.5F),
            new Disc("disc_28", "玉珍（Live in 南京 20240104）", "DOUDOU", 351.5F),
            new Disc("disc_29", "白钻石（Live in 昆明 20231210）", "DOUDOU", 280.56F),
            new Disc("disc_30", "荒唐谣", "DOUDOU", 251.05F),
            new Disc("disc_31", "超度我（Live in 昆明 20231210）", "DOUDOU", 602.22F),
            new Disc("disc_32", "轨道之上", "DOUDOU", 187.14F),
            new Disc("disc_33", "迷宫的入口", "DOUDOU", 107F),
            new Disc("disc_34", "隧道", "DOUDOU", 105.41F),
            new Disc("disc_35", "馬", "DOUDOU", 232.35F),
            new Disc("disc_36", "马（Live in 昆明 20231210）", "DOUDOU", 473.08F),
            new Disc("disc_37", "宝船", "DOUDOU,燕云十六声", 232.5F),
            new Disc("disc_38", "老槐树", "DOUDOU,马帮乐队", 388.97F),
            new Disc("disc_39", "暮野荒原", "吴垚滔,DOUDOU", 250.07F),
            new Disc("disc_40", "佐子", "森川", 213.67F),
            new Disc("disc_41", "阿姐鼓", "森川", 214.1F)
    );

    /** 物品名：唱片 · 曲名 */
    public String itemNameKey() { return "item.perasperaadastra." + this.id; }

    /** 播放时的曲名提示：曲名 — 艺人 */
    public String songNameKey() { return "jukebox_song.perasperaadastra." + this.id; }
}
