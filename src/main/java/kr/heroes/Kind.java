package kr.heroes;

/** 괴수/빌런 목록: id, 등급, 체력, 공격력, 등급점수, 크기, 색 */
public enum Kind {
    BITER("biter", "F", 16, 3, 5, 0.6f, 0.8f, 0.8f),
    ANGLER("angler", "E", 30, 4, 10, 1.0f, 1.0f, 1.0f),
    TOAD("toad", "C", 60, 6, 25, 1.0f, 0.9f, 1.2f),
    MIRROR("mirror", "A", 150, 10, 60, 0.8f, 2.0f, 1.0f),
    GIANT("giant", "S", 300, 14, 120, 1.4f, 2.6f, 1.6f),
    EYES("eyes", "Z", 800, 22, 400, 1.6f, 1.8f, 1.8f),
    APOCAL("apocal", "EX+", 1024, 28, 1000, 1.8f, 2.6f, 2.0f),
    LORD("lord", "SS", 550, 20, 500, 0.7f, 2.0f, 1.3f),
    BREAKER("breaker", "X", 700, 24, 800, 0.7f, 2.0f, 1.3f),
    EYELET("eyelet", "B", 30, 4, 0, 0.6f, 0.6f, 1.0f),
    CLONE("clone", "F", 20, 1, 0, 0.6f, 1.95f, 1.0f);

    public final String id, rank;
    public final double hp, atk;
    public final int points;
    public final float width, height, scale;

    Kind(String id, String rank, double hp, double atk, int points, float width, float height, float scale) {
        this.id = id; this.rank = rank; this.hp = hp; this.atk = atk; this.points = points;
        this.width = width; this.height = height; this.scale = scale;
    }

    /** S등급 이상과 눈알은 몹의 왕이 잡을 수 없음 */
    public boolean capturable() { return this == BITER || this == ANGLER || this == TOAD || this == MIRROR; }
    public boolean boss() { return this == GIANT || this == EYES || this == APOCAL || this == LORD || this == BREAKER; }
}
