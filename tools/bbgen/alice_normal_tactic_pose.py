"""Normal Alice tactic poses, preserving the original form rest and prop policies."""
def append(B, A, rest, props):
    def make(name, ticks, frames):
        a=A(B,name,ticks,rest,props)
        for t,pose in frames:a.at(t,**pose)
        a.done()
    make('bait_retreat',44,[(0,{}),(7,dict(body=(0,24,-5),head=(0,-20,0),arm_r=(80,20,30),fore_r=(100,0,0))),
        (16,dict(body=(-12,35,0),arm_r=(55,0,20),fore_r=(70,0,0),leg_l=(-25,0,0),leg_r=(25,0,0))),
        (24,dict(body=(8,-40,0),chest=(0,-25,0),arm_r=(100,-40,50),fore_r=(50,0,0))),
        (29,dict(body=(15,35,0),arm_r=(75,65,-35),fore_r=(10,0,0))),(38,dict(body=(0,8,0))),(44,{})])
    make('surface_encircle',64,[(0,{}),(8,dict(body=(28,0,-35),arm_l=(130,0,-35),arm_r=(75,0,45))),
        (15,dict(body=(45,0,-55),arm_l=(150,0,-25),arm_r=(65,0,55),leg_l=(55,0,-20),leg_r=(-15,0,20))),
        (23,dict(body=(50,20,-60),arm_r=(145,0,35),arm_l=(65,0,-55),leg_r=(55,0,20),leg_l=(-15,0,-20))),
        (33,dict(body=(32,-35,-35),arm_r=(115,-35,55),fore_r=(35,0,0))),
        (41,dict(body=(18,35,0),arm_r=(80,55,-30),fore_r=(10,0,0))),(55,{}),(64,{})])
    make('whirl_throw',64,[(0,{}),(10,dict(body=(-12,-30,-10),arm_r=(145,-30,60),fore_r=(80,0,0))),
        (21,dict(body=(-18,-35,-12),arm_r=(165,-45,65),fore_r=(45,0,0))),
        (24,dict(body=(18,20,10),arm_r=(80,15,15),fore_r=(15,0,0))),
        (30,dict(body=(5,85,8),arm_r=(65,60,65),fore_r=(35,0,0))),
        (37,dict(body=(0,-85,-10),arm_r=(95,-60,45),fore_r=(40,0,0))),
        (44,dict(body=(-20,-40,-15),arm_r=(140,-45,55),fore_r=(55,0,0))),
        (47,dict(body=(30,45,10),arm_r=(90,70,-25),fore_r=(0,0,0))),
        (55,dict(body=(18,30,5),arm_r=(45,35,15))),(64,{})])
