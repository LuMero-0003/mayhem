"""Dragon breath, drawn at native resolution with the raid UI palette."""
import ui


if __name__ == "__main__":
    ui.start(16, 16)
    ui.stamp(1, 1, """
        .pq....p......
        ..qpno........
        ..opqpo.......
        ...orqp..n....
        ...nqrpo.p....
        ....prrpnpo...
        ....oqrrqp....
        .o...prrrp..qo
        .po.npqrrqn.qp
        .qpopqrrrqp.pn
        oprqqrrsrrqpqo
        npoqpqqqqqpopn
        .bmnooppoponm.
        ...abmmnnmba..
    """)
    ui.stamp(2, 5, "q")
    ui.stamp(11, 2, "q")
    ui.stamp(13, 5, "p")
    ui.outline()
    ui.save("icon_breath")
