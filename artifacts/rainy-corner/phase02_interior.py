# 第二阶段：室内动线、货架、冷柜和柜台。
for index,x in enumerate([-1.8,.2,2.2]):
    cube('ShelfBack_'+str(index),(x,1.8,1.54),(.075,2.7,1.6),M['cream'],'Interior')
    for level,z in enumerate([.92,1.48,2.04]):
        cube(f'Shelf_{index}_{level}',(x,1.8,z),(.92,2.8,.065),M['white'],'Interior')
        cube(f'ShelfPriceStrip_{index}_{level}',(x, .39,z+.035),(.92,.025,.08),M['yellow'],'Interior',0)
    for y in [.47,3.13]:
        cube(f'ShelfUpright_{index}_{y}',(x,y,1.52),(.08,.08,1.7),M['metal'],'Interior')
for i,x in enumerate([-2.0,.55,3.1]):
    cube('FridgeBody_'+str(i),(x,5.02,2.04),(2.25,.65,2.55),M['ink'],'Interior')
    cube('FridgeBack_'+str(i),(x,5.10,2.03),(2.10,.10,2.30),M['blue'],'Interior')
    for level,z in enumerate([1.12,1.78,2.44]):
        cube(f'FridgeShelf_{i}_{level}',(x,4.77,z),(2.10,.46,.045),M['white'],'Interior',0)
    for side in [-1,1]:
        cube(f'FridgeFrame_{i}_{side}',(x+side*1.10,4.66,2.02),(.045,.065,2.55),M['metal'],'Interior',0)
    cube('FridgeGlass_'+str(i),(x,4.60,2.02),(2.10,.02,2.42),M['glass'],'Interior',0)
    cube('FridgeHandle_'+str(i),(x+.85,4.54,2.0),(.035,.04,.48),M['white'],'Interior')
    text('FridgeLabel_'+str(i),['DRINKS','FRESH','COOL'][i],(x,4.62,3.40),.19,M['mint'],'Interior')
cube('Checkout',(3.85,-.22,1.29),(2.55,.95,1.05),M['wood'],'Interior')
cube('CheckoutTop',(3.85,-.22,1.85),(2.72,1.06,.12),M['cream'],'Interior')
cube('Till',(3.75,-.12,2.06),(.43,.35,.32),M['ink'],'Interior')
screen=cube('TillScreen',(3.75,-.33,2.14),(.33,.025,.19),M['mint'],'Interior',0)
cube('CoffeeMachine',(4.7,-.05,2.16),(.40,.40,.56),M['ink'],'Interior')
cube('CoffeePanel',(4.7,-.265,2.24),(.30,.025,.22),M['white'],'Interior',0)
for i in range(2):
    cylinder('CoffeeCup_'+str(i),(4.56+i*.23,-.49,1.98),.065,.14,M['white'],'Interior')
cube('OdenBase',(2.93,-.19,2.00),(.73,.49,.18),M['metal'],'Interior')
cube('OdenBroth',(2.93,-.19,2.10),(.64,.40,.025),M['yellow'],'Interior',0)
for x in [2.60,3.26]: cube('OdenCase_'+str(x),(x,-.19,2.29),(.025,.48,.40),M['glass'],'Interior',0)
cube('OdenLid',(2.93,-.19,2.50),(.76,.51,.04),M['white'],'Interior')
text('CheckoutLabel','COFFEE  &  ODEN',(3.85,-.72,1.50),.16,M['warm'],'Interior')
cube('BentoFreezer',(-2.85,3.3,1.21),(.72,1.5,.88),M['white'],'Interior')
cube('BentoFreezerGlass',(-2.85,3.3,1.68),(.65,1.40,.035),M['glass'],'Interior',0)
cube('MagazineRack',(-2.87,-.15,1.25),(.55,.60,.95),M['ink'],'Interior')
text('MagazineTitle','READ',(-2.87,-.46,1.84),.14,M['white'],'Interior')
cube('BackroomDoor',(4.78,5.32,1.89),(.85,.055,2.25),M['roof'],'Interior')
text('StaffOnly','STAFF',(4.78,5.28,2.15),.12,M['white'],'Interior')
cube('DoorKnob',(5.03,5.23,1.77),(.055,.07,.055),M['yellow'],'Interior')
for i in range(3):
    cube('FloorGuide_'+str(i),(.86,-.87+i*.30,.77),(.06,.13,.008),M['teal'],'Interior',0)
stage(2,['ShelfBack_0','FridgeBody_0','Checkout','CoffeeMachine','OdenBase','BentoFreezer','MagazineRack','BackroomDoor'])
