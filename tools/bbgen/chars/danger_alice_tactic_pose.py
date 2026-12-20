"""Additive tactics pose contract: rush tell16/travel40/recover60; cutoff16/28/40/recover60."""
def add_tactics(B):
    from alice import A
    for name in ('wall_reflect_rush', 'escape_cutoff'):
        a=A(B,name,60,{},[],False)
        if name=='wall_reflect_rush':
            a.rot('chest',(0,0,0,0),(10,-20,20,0),(16,-35,30,0),(39,-35,-30,0),(52,10,0,0),(60,0,0,0))
            a.rot('head',(0,0,0,0),(10,15,-20,0),(39,15,20,0),(60,0,0,0))
        else:
            a.rot('chest',(0,0,0,0),(10,0,-30,0),(16,-15,-40,0),(22,0,30,0),(28,-15,40,0),(34,15,0,0),(40,-25,0,0),(60,0,0,0))
            a.rot('head',(0,0,0,0),(10,0,20,0),(22,0,-20,0),(40,15,0,0),(60,0,0,0))
        for side, sign in (('l',-1),('r',1)):
            if name=='wall_reflect_rush':
                a.rot('arm_'+side,(0,0,0,0),(10,55,sign*25,sign*35),(16,95,sign*10,sign*20),(39,95,-sign*20,sign*20),(52,-15,0,0),(60,0,0,0))
                a.rot('fore_'+side,(0,0,0,0),(10,-70,0,0),(16,-20,0,0),(39,-20,0,0),(60,0,0,0))
                a.rot('hand_'+side,(0,0,0,0),(10,-30,0,sign*15),(16,25,0,0),(39,25,0,0),(60,0,0,0))
            else:
                contact=16 if side=='l' else 28
                a.rot('arm_'+side,(0,0,0,0),(contact-6,45,-sign*65,sign*65),(contact,100,sign*50,-sign*20),(contact+5,0,sign*70,0),(34,60,-sign*20,sign*40),(40,110,0,0),(60,0,0,0))
                a.rot('fore_'+side,(0,0,0,0),(contact-6,-80,0,0),(contact,-15,0,0),(34,-65,0,0),(40,-10,0,0),(60,0,0,0))
                a.rot('hand_'+side,(0,0,0,0),(contact-6,-35,0,sign*25),(contact,30,0,-sign*15),(34,-30,0,0),(40,35,0,0),(60,0,0,0))
        a.done()
