"""Spiked tail sweep, drawn at native resolution with the raid UI palette."""
import ui


if __name__ == "__main__":
    ui.start(16, 16)
    ui.stamp(1, 1, """
        ......nopqpo..
        ....opqp..qp..
        ...p.....kpk.o
        .ed.....oqrqpn
        .dcb..j.krspok
        .dcbaig.kqqpon
        .edcbh..opnmck
        .dcba...k.deb.
        .bedckhj.kcba.
        .bccbihk.edba.
        ..bedcckdcba..
        ..abcdedcba...
        ...abbbbba....
        ....aaaaa.....
    """)
    ui.outline()
    ui.save("icon_tail")
