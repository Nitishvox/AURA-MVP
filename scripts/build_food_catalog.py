"""Build the South Indian food catalogue JSON from compact rows.

Nutrition values are rounded prototype estimates for reference ranges, not
laboratory measurements. Every record carries its source and confidence.
"""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "data" / "foods" / "south_indian_foods.json"

REGIONS = {
    "TN": "Tamil Nadu",
    "KL": "Kerala",
    "KA": "Karnataka",
    "AP": "Andhra Pradesh",
    "TG": "Telangana",
}
ALL = "TN,KL,KA,AP,TG"
MEALS = {"b": "breakfast", "l": "lunch", "d": "dinner", "s": "snack", "dr": "beverage"}
SOURCE = "AURA prototype estimate (reference ranges: ICMR-NIN IFCT 2017; USDA FoodData Central)"

# id | name | category | regions | meals | serving unit | serving g/ml | kcal | protein | carbs | fat | fibre | aliases | recipe
ROWS = r"""
idli|Idli|breakfast|ALL|b,s|1 piece|40|39|2.0|8.0|0.2|0.4|idly,steamed rice cake,idlis|Ferment rice and urad dal batter overnight. Steam small portions for 10-12 minutes.
plain-dosa|Plain Dosa|breakfast|ALL|b,d|1 dosa|70|133|3.5|20.0|4.0|1.0|dosa,dosai,sada dosa|Spread fermented rice-urad batter thinly on a hot griddle. Cook with a little oil until crisp.
masala-dosa|Masala Dosa|breakfast|ALL|b,s|1 dosa|180|387|7.0|50.0|17.0|3.0|masala dosai,masala dose|Fill a crisp dosa with sauteed potato and onion masala.
ghee-roast-dosa|Ghee Roast Dosa|breakfast|TN,KA|b,s|1 dosa|160|420|7.0|52.0|20.0|2.5|ghee dosa,roast dosa|Cook dosa in ghee until golden and crisp.
rava-dosa|Rava Dosa|breakfast|TN,KA,AP|b,s|1 dosa|90|210|4.0|28.0|9.0|1.2|semolina dosa,rava dosai|Pour thin semolina batter on a hot griddle. Drizzle oil and cook until crisp.
medu-vada|Medu Vada|breakfast|ALL|b,s|1 piece|50|160|4.0|15.0|10.0|1.5|vada,urad vada,ulundu vadai|Shape urad dal batter into rings. Deep-fry until golden.
sambar|Sambar|curry|ALL|b,l,d|1 bowl|150|95|5.0|12.0|3.0|2.5|sambhar,kuzhambu|Simmer toor dal with tamarind, vegetables and sambar masala.
coconut-chutney|Coconut Chutney|condiment|ALL|b,s|2 tbsp|30|68|1.2|3.0|6.0|1.5|thengai chutney,kobbari pachadi|Grind fresh coconut with green chilli, roasted gram and mustard tempering.
upma|Upma|breakfast|ALL|b,s|1 bowl|150|210|5.0|32.0|7.0|2.5|uppuma,uppittu,upma|Roast semolina. Cook with tempered mustard, curry leaves, vegetables and water.
ven-pongal|Ven Pongal|breakfast|TN|b|1 bowl|180|320|8.0|42.0|12.0|2.5|khara pongal,pongal|Cook rice and moong dal with cumin, pepper and ghee tempering.
poha|Poha|breakfast|AP,TG,KA|b,s|1 bowl|150|250|5.0|38.0|9.0|2.0|pau bhaji,flattened rice,atukulu|Rinse flattened rice. Toss with onion, peanuts, turmeric and curry leaves.
pesarattu|Pesarattu|breakfast|AP,TG|b,s|1 dosa|100|210|10.0|26.0|7.0|3.5|green gram dosa,pesara dosa|Grind whole green gram with ginger and green chilli. Cook like a dosa.
appam|Appam|breakfast|KL,TN|b,d|1 piece|60|100|1.8|20.0|1.2|0.8|palappam,appom|Ferment rice batter with coconut milk and yeast. Cook in an appachatti.
puttu|Puttu|breakfast|KL,TN|b|1 serving|150|270|5.0|48.0|6.0|4.0|puttu,rice puttu|Steam layered rice flour and coconut in a puttu maker.
kadala-curry|Kadala Curry|curry|KL|b,l,d|1 bowl|150|210|9.0|20.0|10.0|6.0|chana curry,black chana curry|Cook black chickpeas with coconut, onion, tomato and curry masala.
steamed-rice|Steamed Rice|staple|ALL|l,d|1 bowl|150|200|4.2|44.0|0.4|0.8|cooked rice,white rice,sadam,annam|Boil or steam milled rice until soft.
rasam|Rasam|soup|ALL|l,d|1 bowl|150|60|2.5|8.0|2.0|1.5|saaru,charu|Simmer tamarind water with tomato, rasam powder and tempered spices.
avial|Avial|curry|KL,TN|b,l,d|1 bowl|150|165|3.5|12.0|11.0|4.0|aviyal,avial|Cook mixed vegetables in coconut-cumin paste with curd and coconut oil.
cabbage-thoran|Cabbage Thoran|side|KL|b,l,d|1 bowl|100|105|2.5|8.0|7.0|3.5|thoran,cabbage poriyal|Stir-fry cabbage with grated coconut, green chilli and mustard.
curd-rice|Curd Rice|rice|ALL|l,d|1 bowl|180|260|7.0|42.0|7.0|0.8|thayir sadam,majjige anna,perugu annam|Mix cooked rice with curd, tempered mustard, ginger and curry leaves.
lemon-rice|Lemon Rice|rice|ALL|l,d|1 bowl|180|310|5.5|48.0|10.0|1.5|chitranna,nimmakaya annam|Toss rice with lemon juice, peanuts and turmeric tempering.
bisi-bele-bath|Bisi Bele Bath|rice|KA|b,l,d|1 bowl|180|300|9.0|48.0|8.0|4.0|bisi bela bath,bisibelebath|Cook rice, dal and vegetables with bisi bele bath masala and tamarind.
vangi-bath|Vangi Bath|rice|KA|b,l,d|1 bowl|180|290|6.0|45.0|9.0|3.5|brinjal rice,vaangi bath|Cook rice with brinjal, vangi bath masala, peanuts and curry leaves.
pappu-charu|Pappu Charu|soup|AP,TG|b,l,d|1 bowl|150|130|8.0|15.0|4.0|4.0|pappu charu,thatilo pappu|Simmer toor dal with tamarind, tomato, green chilli and tempering.
gongura-pachadi|Gongura Pachadi|condiment|AP,TG|b,l,d|2 tbsp|30|45|1.0|4.0|2.5|1.8|sorrel chutney,pulicha keerai|Cook sorrel leaves with green chilli and garlic. Temper with mustard and oil.
chapati|Chapati|bread|ALL|b,l,d|1 piece|40|104|3.0|18.0|2.0|2.0|roti,phulka|Knead whole wheat flour with water. Cook on a hot tawa.
malabar-parotta|Malabar Parotta|bread|KL,TN|b,l,d|1 piece|70|260|5.0|34.0|12.0|1.2|parotta,kerala parotta|Layer maida dough with oil. Coil, flatten and fry on a tawa.
idiyappam|Idiyappam|breakfast|KL,TN|b,d|2 pieces|100|180|3.0|40.0|0.8|1.0|string hoppers,noolappam|Press steamed rice dough through a string-hopper mould. Steam briefly.
chicken-curry|Chicken Curry|curry|ALL|l,d|1 bowl|200|290|26.0|8.0|17.0|1.5|kozhi curry,kodi kura|Cook chicken with onion, tomato, ginger, garlic and regional spices.
kerala-fish-curry|Kerala Fish Curry|curry|KL|b,l,d|1 bowl|200|240|24.0|7.0|13.0|1.2|meen curry,fish curry|Simmer fish in coconut milk, kudampuli and spices.
chettinad-chicken|Chettinad Chicken|curry|TN|l,d|1 bowl|200|310|27.0|9.0|18.0|2.0|chettinad kozhi|Cook chicken with roasted Chettinad spice blend and coconut.
chicken-biryani|Chicken Biryani|rice|AP,TG,TN,KA|l,d|1 plate|350|620|32.0|78.0|20.0|3.0|hyderabadi biryani,murgh biryani|Layer marinated chicken and par-boiled basmati rice. Dum-cook with saffron and herbs.
veg-biryani|Vegetable Biryani|rice|ALL|l,d|1 plate|300|480|11.0|72.0|16.0|5.0|veg biryani,vegetable dum biryani|Layer vegetables and par-boiled rice with biryani masala. Dum-cook.
curd|Curd|dairy|ALL|l,d,s|1 cup|150|90|5.0|7.0|5.0|0.0|yogurt,dahi,thayir,mosaru,perugu|Ferment boiled milk with a starter culture.
papad|Papad|side|ALL|l,d|1 piece|12|45|1.8|6.0|1.6|0.8|papadum,appalam|Roast or fry thin lentil wafers.
masala-vada|Masala Vada|snack|ALL|s|1 piece|45|130|4.0|12.0|7.5|2.5|chana dal vada,paruppu vadai|Coarsely grind chana dal with onion, fennel and curry leaves. Fry until crisp.
punugulu|Punugulu|snack|AP,TG|s|6 pieces|100|230|6.0|30.0|10.0|2.5|punukulu,uddu bonda|Fry small spoonfuls of fermented idli-dosa batter.
mirchi-bajji|Mirchi Bajji|snack|AP,TG,TN|s|1 piece|60|150|3.0|16.0|8.5|2.0|mirapakaya bajji,chilli bajji|Dip slit green chillies in gram flour batter. Deep-fry.
bonda|Bonda|snack|TN,KA,AP|s|1 piece|50|150|3.5|18.0|7.5|1.5|aloo bonda,batata vada|Wrap spiced potato filling in gram flour batter. Deep-fry.
banana-chips|Banana Chips|snack|KL,TN|s|30 g|30|160|1.0|18.0|9.5|2.0|upperi,vaazhakkai chips|Slice raw nendran banana thinly. Fry in coconut oil and salt.
murukku|Murukku|snack|TN,KL,KA,AP|s|30 g|30|140|2.5|18.0|6.5|1.5|chakli,muruku|Knead rice flour, urad flour and sesame. Pipe into spirals and fry.
kerala-mixture|Kerala Mixture|snack|KL|s|30 g|30|145|3.5|17.0|7.0|2.0|mixture,avu mixture|Toss fried sev, peanuts, curry leaves and spices.
semiya-payasam|Semiya Payasam|dessert|ALL|s|1 bowl|150|280|6.0|45.0|8.0|1.0|seviyan kheer,payasam|Simmer roasted vermicelli in milk with sugar, cardamom and nuts.
rava-kesari|Rava Kesari|dessert|ALL|s|1 piece|80|260|3.0|42.0|9.0|1.0|kesari,kesari bath,sheera|Roast semolina. Cook with sugar, ghee, saffron and cashews.
mysore-pak|Mysore Pak|dessert|KA|s|1 piece|40|210|2.5|24.0|12.0|0.5|mysurpa|Cook gram flour, ghee and sugar syrup until set. Cut into pieces.
filter-coffee|Filter Coffee|beverage|ALL|dr|1 cup|150|80|3.0|9.0|3.5|0.0|kaapi,coffee|Brew decoction in a filter. Mix with hot milk and sugar.
masala-chai|Masala Chai|beverage|ALL|dr|1 cup|150|70|2.5|9.0|2.8|0.2|tea,chaya,chai|Boil tea leaves with milk, ginger, cardamom and sugar.
buttermilk|Buttermilk|beverage|ALL|dr|1 glass|200|40|3.0|4.5|1.2|0.0|chaas,neer mor,masala majjige|Blend curd with water, salt, ginger and curry leaves.
tender-coconut-water|Tender Coconut Water|beverage|ALL|dr|1 glass|250|46|0.5|10.0|0.2|0.0|coconut water,elaneer|Serve fresh from a tender coconut.
lime-juice|Lime Juice|beverage|ALL|dr|1 glass|200|45|0.2|11.0|0.1|0.2|nimbu pani,sharbat|Mix lime juice, water, sugar or salt and ice.
mango-lassi|Mango Lassi|beverage|ALL|dr|1 glass|200|160|4.0|28.0|4.0|1.0|lassi,aam lassi|Blend curd, mango pulp, sugar and cardamom.
whole-wheat-bread|Whole Wheat Bread|packaged|ALL|b|2 slices|60|150|6.0|28.0|2.0|4.0|bread,toast|Packaged whole wheat sandwich bread.
instant-oats|Instant Oats|packaged|ALL|b|1 packet|40|150|5.0|27.0|3.0|4.0|oats porridge,masala oats|Cook the packet with hot water or milk as directed.
toned-milk|Toned Milk|packaged|ALL|b,s,dr|1 glass|200|116|6.6|9.6|6.0|0.0|milk,paal,haalu|Pasteurised toned milk.
marie-biscuits|Marie Biscuits|packaged|ALL|s|3 biscuits|24|110|1.8|18.0|3.2|0.6|biscuits,tea biscuits|Packaged tea-time biscuits.
veg-fried-rice|Vegetable Fried Rice|rice|ALL|l,d|1 plate|300|420|9.0|66.0|14.0|4.0|fried rice,veg rice|Stir-fry cooked rice with vegetables, soy sauce and pepper.
egg-curry|Egg Curry|curry|ALL|l,d|1 bowl|200|260|14.0|8.0|18.0|1.5|anda curry,muttai kuzhambu|Simmer boiled eggs in onion-tomato masala.
dal-tadka|Dal Tadka|curry|ALL|l,d|1 bowl|180|180|10.0|22.0|6.0|5.0|dal fry,toor dal|Cook toor dal. Add cumin, garlic and chilli tempering.
tomato-rice|Tomato Rice|rice|ALL|l,d|1 bowl|180|300|5.5|47.0|10.0|2.0|thakkali sadam,tomato bath|Cook rice with tomato masala, curry leaves and peanuts.
puliyogare|Puliyogare|rice|KA,TN|b,l,d|1 bowl|180|290|5.0|46.0|10.0|3.0|tamarind rice,pulihora|Mix rice with tamarind paste, peanuts and tempering.
ragi-mudde|Ragi Mudde|staple|KA|b,l,d|1 ball|150|180|4.0|38.0|1.0|5.0|finger millet ball,ragi ball|Cook finger millet flour in water until firm. Shape into balls.
kerala-veg-stew|Kerala Vegetable Stew|curry|KL|b,l,d|1 bowl|200|190|3.5|14.0|13.0|3.0|ishtu,veg stew|Simmer vegetables in coconut milk with ginger, green chilli and whole spices.
chicken-65|Chicken 65|starter|ALL|s,d|100 g|100|280|22.0|14.0|15.0|1.0|chicken sixty five|Marinate chicken with chilli, ginger and curd. Deep-fry and toss with curry leaves.
mysore-masala-dosa|Mysore Masala Dosa|breakfast|KA|b,s|1 dosa|200|430|8.0|54.0|20.0|3.5|mysore dose,karnataka masala dosa|Spread dosa batter. Smear red chilli-garlic chutney, add potato masala and cook with ghee.
neer-dosa|Neer Dosa|breakfast|KA,KL|b,d|3 pieces|150|180|3.0|36.0|2.0|1.0|neer dose,rice lace dosa|Grind soaked rice with water into a thin batter. Swirl on a hot griddle and steam.
set-dosa|Set Dosa|breakfast|KA,TN,AP|b|3 pieces|180|290|7.0|46.0|8.0|2.0|set dose,sponge dosa|Ferment rice and poha batter. Cook small thick dosas on a griddle.
onion-uttapam|Onion Uttapam|breakfast|ALL|b,s|1 piece|120|220|5.5|34.0|6.5|2.0|uthappam,uttapa|Pour thick fermented batter on a griddle. Top with onion, green chilli and coriander. Cook both sides.
rava-uttapam|Rava Uttapam|breakfast|ALL|b,s|1 piece|110|230|5.0|32.0|9.0|1.5|semolina uttapam,rava uthappam|Mix semolina, curd, onion and green chilli. Cook small thick pancakes with oil.
kuzhi-paniyaram|Kuzhi Paniyaram|breakfast|TN,KL|b,s|6 pieces|150|270|6.0|38.0|10.0|2.5|paniyaram,kuzhi appam|Pour fermented dosa batter into a paniyaram pan with tempered onion and curry leaves. Fry until golden.
adai|Adai|breakfast|TN|b,l|1 piece|100|210|9.0|30.0|6.0|4.0|adai dosa,lentil pancake|Grind rice with mixed dals and red chilli. Cook thick adai on a griddle with oil.
sakkarai-pongal|Sakkarai Pongal|sweet|TN,KA,AP|b,s|1 bowl|150|330|5.0|52.0|11.0|2.0|sweet pongal,jaggery pongal|Cook rice and moong dal. Add jaggery syrup, ghee, cardamom and cashew tempering.
kothu-parotta|Kothu Parotta|main|TN|b,l,d,s|1 plate|250|520|14.0|58.0|25.0|2.5|kothu porotta,parotta kothu|Shred cooked parotta and toss on a hot griddle with onion, tomato, egg or vegetables and salna gravy.
mutton-kuzhambu|Mutton Kuzhambu|curry|TN|b,l,d|1 bowl|200|340|26.0|8.0|22.0|1.5|mutton curry,goat curry|Cook mutton with onion, tomato, ginger, garlic and roasted spice masala.
meen-kuzhambu|Meen Kuzhambu|curry|TN|b,l,d|1 bowl|200|230|24.0|7.0|12.0|1.5|fish kuzhambu,fish curry|Cook fish pieces in tamarind, tomato and spice gravy with curry leaves.
vada-curry|Vada Curry|curry|TN|b,l,d|1 bowl|180|290|8.0|22.0|18.0|2.5|vadai curry|Steam or lightly fry lentil vadas. Simmer them in onion-tomato masala gravy.
mor-kuzhambu|Mor Kuzhambu|curry|TN|b,l,d|1 bowl|150|130|4.0|11.0|8.0|2.5|more kuzhambu,buttermilk curry|Simmer vegetables in spiced curd and coconut paste. Temper with mustard and curry leaves.
beans-poriyal|Beans Poriyal|side|TN|b,l,d|1 bowl|100|95|2.5|8.0|6.0|3.5|beans curry,beans palya|Stir-fry chopped beans with grated coconut, green chilli and mustard tempering.
keerai-kootu|Keerai Kootu|side|TN|b,l,d|1 bowl|150|140|6.0|14.0|6.0|5.0|spinach kootu,greens kootu|Cook greens with moong dal and coconut-cumin paste. Temper with mustard and curry leaves.
ennai-kathirikai|Ennai Kathirikai Kuzhambu|curry|TN|b,l,d|1 bowl|150|190|3.0|14.0|14.0|4.0|stuffed brinjal curry,kathirikai kuzhambu|Stuff small brinjals with spice powder. Simmer in sesame oil, tamarind and jaggery gravy.
paruppu-vadai|Paruppu Vadai|snack|TN,AP|b,s|2 pieces|60|150|6.0|15.0|7.0|2.5|amai vadai,chana dal vada|Coarsely grind chana dal with onion, curry leaves and chilli. Shape and deep-fry.
mysore-bonda|Mysore Bonda|snack|KA,TN|b,s|2 pieces|80|190|4.0|24.0|9.0|1.5|bonda,mangalore bonda|Mix curd with flour, coconut, green chilli and ginger. Deep-fry small round bondas.
sundal|Chana Sundal|snack|ALL|s|1 bowl|120|190|9.0|26.0|6.0|6.0|chickpea sundal,kadalai sundal|Boil chickpeas. Toss with mustard, curry leaves, coconut and green chilli tempering.
coconut-rice|Coconut Rice|rice|ALL|b,l,d|1 bowl|180|320|5.0|46.0|12.0|2.0|thengai sadam,kobbari annam|Toss cooked rice with grated coconut, mustard, curry leaves, peanuts and turmeric tempering.
andhra-pulihora|Andhra Pulihora|rice|AP,TG|b,l,d|1 bowl|180|290|5.0|47.0|9.0|2.5|chintapandu pulihora,pulihora rice|Mix cooked rice with tamarind paste, turmeric, peanuts and mustard tempering.
gutti-vankaya-kura|Gutti Vankaya Kura|curry|AP,TG|b,l,d|1 bowl|180|230|5.0|14.0|16.0|5.0|stuffed brinjal curry,andhra gutti vankaya|Stuff small brinjals with peanut-sesame masala. Cook in a tangy tamarind gravy.
andhra-chicken-curry|Andhra Chicken Curry|curry|AP,TG|b,l,d|1 bowl|200|320|27.0|8.0|20.0|1.5|kodi kura,chicken iguru|Cook chicken with onion, tomato, ginger, garlic, red chilli and curry leaves.
gongura-mutton|Gongura Mutton|curry|AP,TG|b,l,d|1 bowl|200|350|27.0|8.0|23.0|2.5|sorrel mutton,pulicha mutton|Slow-cook mutton with sorrel leaves, green chilli, onion and spice masala.
chepala-pulusu|Chepala Pulusu|curry|AP,TG|b,l,d|1 bowl|200|240|24.0|8.0|13.0|1.5|andhra fish pulusu,fish curry|Simmer fish in tamarind, onion, tomato and chilli gravy.
hyderabadi-chicken-biryani|Hyderabadi Chicken Biryani|rice|TG,AP|b,l,d|1 plate|300|520|28.0|58.0|19.0|2.5|chicken dum biryani,hyderabadi biryani|Layer marinated chicken and partly cooked basmati rice with saffron and herbs. Cook on low dum heat.
hyderabadi-veg-biryani|Hyderabadi Veg Biryani|rice|TG,AP|b,l,d|1 plate|300|450|9.0|64.0|16.0|4.5|vegetable dum biryani,veg biryani|Layer vegetables and curd marinade with basmati rice, saffron and fried onion. Cook on dum.
haleem|Hyderabadi Haleem|main|TG|b,l,d|1 bowl|200|340|22.0|30.0|14.0|3.0|hyderabadi haleem,gosht haleem|Slow-cook mutton or chicken with broken wheat, moong dal and spices. Pound to a smooth thick consistency.
mirchi-ka-salan|Mirchi Ka Salan|curry|TG,AP|b,l,d|1 bowl|150|210|3.5|16.0|15.0|3.5|chilli salan,mirchi salan|Simmer whole green chillies in peanut-sesame masala with tamarind and curd.
bagara-baingan|Bagara Baingan|curry|TG,AP|b,l,d|1 bowl|180|240|4.5|15.0|18.0|5.5|hyderabadi baingan,stuffed eggplant|Stuff small brinjals with peanut-sesame-coconut masala. Simmer in tamarind gravy.
sarva-pindi|Sarva Pindi|breakfast|TG|b,s|1 piece|100|210|5.0|28.0|9.0|2.5|tapala roti,ginnappa rotte|Mix rice flour with chana dal, green chilli, onion and curry leaves. Pat into a pan and cook crisp.
kerala-fish-molee|Kerala Fish Molee|curry|KL|b,l,d|1 bowl|200|260|24.0|8.0|15.0|1.5|fish molee,fish stew|Simmer fish in coconut milk with onion, tomato, ginger, green chilli and turmeric.
erissery|Erissery|curry|KL|b,l,d|1 bowl|150|190|5.0|18.0|11.0|4.5|mathanga erissery,pumpkin curry|Cook pumpkin and cowpea with coconut-cumin paste. Temper with mustard and coconut.
olan|Olan|side|KL|b,l,d|1 bowl|150|120|2.0|8.0|9.0|3.0|kerala olan,ash gourd curry|Simmer ash gourd and cowpea in thin coconut milk with green chilli and curry leaves.
pulissery|Pulissery|curry|KL|b,l,d|1 bowl|150|140|4.0|12.0|8.0|2.0|mor kuzhambu,moru curry|Simmer vegetables in turmeric water. Add coconut-cumin paste and curd. Temper with mustard.
palada-payasam|Palada Payasam|sweet|KL|s|1 bowl|150|290|5.0|42.0|11.0|1.0|palada pradhaman,rice ada kheer|Cook rice ada in milk and water until soft. Sweeten with sugar and finish with ghee and cardamom.
jigarthanda|Jigarthanda|beverage|TN|s,dr|1 glass|250|230|5.0|32.0|9.0|1.0|madurai jigarthanda,cold almond drink|Layer chilled milk, almond gum, sarsaparilla syrup and ice cream in a tall glass.
"""

# Native-script names for well-known dishes. Other items repeat the English name.
REGIONAL_NAMES = {
    "idli": {"ta": "இட்லி", "ml": "ഇഡ്ഡലി", "kn": "ಇಡ್ಲಿ", "te": "ఇడ్లీ"},
    "plain-dosa": {"ta": "தோசை", "ml": "ദോശ", "kn": "ದೋಸೆ", "te": "దోసె"},
    "masala-dosa": {"ta": "மசால் தோசை", "ml": "മസാല ദോശ", "kn": "ಮಸಾಲೆ ದೋಸೆ", "te": "మసాలా దోస"},
    "sambar": {"ta": "சாம்பார்", "ml": "സാമ്പാർ", "kn": "ಸಾಂಬಾರ್", "te": "సాంబార్"},
    "upma": {"ta": "உப்புமா", "ml": "ഉപ്പുമാവ്", "kn": "ಉಪ್ಪಿಟ್ಟು", "te": "ఉప్మా"},
    "ven-pongal": {"ta": "வெண் பொங்கல்", "ml": "വെണ്പൊങ്ങൽ", "kn": "ಖಾರ ಪೊಂಗಲ್", "te": "వెన్న పొంగల్"},
    "appam": {"ta": "ஆப்பம்", "ml": "അപ്പം", "kn": "ಅಪ್ಪಂ", "te": "అప్పం"},
    "puttu": {"ta": "புட்டு", "ml": "പുട്ട്", "kn": "ಪುಟ್ಟು", "te": "పుట్టు"},
    "rasam": {"ta": "ரசம்", "ml": "രസം", "kn": "ರಸಂ", "te": "రసం"},
    "avial": {"ta": "அவியல்", "ml": "അവിയൽ", "kn": "ಅವಿಯಲ್", "te": "అవియల్"},
    "curd-rice": {"ta": "தயிர் சாதம்", "ml": "തൈര് സാദം", "kn": "ಮೊಸರು ಅನ್ನ", "te": "పెరుగు అన్నం"},
    "bisi-bele-bath": {"ta": "பிசிபேள பாத்", "ml": "ബിസിബേലെ ബാത്ത്", "kn": "ಬಿಸಿಬೇಳೆಬಾತ್", "te": "బిసిబేలె బాత్"},
    "pappu-charu": {"ta": "பப்பு சாரு", "ml": "പപ്പു ചാറു", "kn": "ಪಪ್ಪು ಚಾರು", "te": "పప్పు చారు"},
    "malabar-parotta": {"ta": "பரோட்டா", "ml": "പൊറോട്ട", "kn": "ಪರೋಟ", "te": "పరోటా"},
    "idiyappam": {"ta": "இடியாப்பம்", "ml": "ഇടിയപ്പം", "kn": "ಇಡಿಯಪ್ಪಂ", "te": "ఇడియప్పం"},
    "semiya-payasam": {"ta": "பாயாசம்", "ml": "പായസം", "kn": "ಪಾಯಸ", "te": "పాయసం"},
    "rava-kesari": {"ta": "கேசரி", "ml": "കേസരി", "kn": "ಕೇಸರಿ ಬಾತ್", "te": "కేసరి"},
    "filter-coffee": {"ta": "பில்டர் காபி", "ml": "ഫിൽട്ടർ കോഫി", "kn": "ಫಿಲ್ಟರ್ ಕಾಫಿ", "te": "ఫిల్టర్ కాఫీ"},
    "masala-chai": {"ta": "மசால் டீ", "ml": "മസാല ചായ", "kn": "ಮಸಾಲ ಚಹಾ", "te": "మసాలా టీ"},
    "buttermilk": {"ta": "நீர் மோர்", "ml": "സംഭാരം", "kn": "ಮಜ್ಜಿಗೆ", "te": "మజ్జిగ"},
    "lemon-rice": {"ta": "எலுமிச்சை சாதம்", "ml": "നാരങ്ങ സാദം", "kn": "ಚಿತ್ರಾನ್ನ", "te": "నిమ్మకాయ అన్నం"},
    "kadala-curry": {"ta": "கடலை கறி", "ml": "കടല കറി", "kn": "ಕಡಲೆ ಕಾಳು ಸಾರು", "te": "శనగల కూర"},
    "gongura-pachadi": {"ta": "புளிச்ச கீரை", "ml": "പുളിച്ചീര", "kn": "ಗೊಂಗುರ ಪಚ್ಚಡಿ", "te": "గోంగూర పచ్చడి"},
    "mysore-masala-dosa": {"ta": "மைசூர் மசால் தோசை", "ml": "മൈസൂർ മസാല ദോശ", "kn": "ಮೈಸೂರು ಮಸಾಲೆ ದೋಸೆ", "te": "మైసూర్ మసాలా దోస"},
    "neer-dosa": {"ta": "நீர் தோசை", "ml": "നീർദോശ", "kn": "ನೀರ್ ದೋಸೆ", "te": "నీరు దోసె"},
    "kothu-parotta": {"ta": "கொத்து பரோட்டா", "ml": "കൊത്തു പൊറോട്ട", "kn": "ಕೊತ್ತು ಪರೋಟ", "te": "కొత్తు పరోటా"},
    "hyderabadi-chicken-biryani": {"ta": "ஹைதராபாதி சிக்கன் பிரியாணி", "ml": "ഹൈദരാബാദി ചിക്കൻ ബിരിയാണി", "kn": "ಹೈದರಾಬಾದ್ ಚಿಕನ್ ಬಿರಿಯಾನಿ", "te": "హైదరాబాదీ చికెన్ బిరియానీ"},
    "haleem": {"ta": "ஹலீம்", "ml": "ഹലീം", "kn": "ಹಲೀಮ್", "te": "హలీమ్"},
    "palada-payasam": {"ta": "பாலடா பாயாசம்", "ml": "പാലട പായസം", "kn": "ಪಾಲಡಾ ಪಾಯಸ", "te": "పాలడా పాయసం"},
}


def build() -> list[dict]:
    items: list[dict] = []
    for line in ROWS.strip().splitlines():
        parts = [p.strip() for p in line.split("|")]
        if len(parts) != 14:
            raise ValueError(f"Bad row ({len(parts)} columns): {line[:60]}")
        (item_id, name, category, regions, meals, unit, grams, kcal, protein, carbs, fat, fibre, aliases, recipe) = parts
        region_list = [REGIONS[r] for r in (ALL.split(",") if regions == "ALL" else regions.split(","))]
        regional = REGIONAL_NAMES.get(item_id, {k: name for k in ("ta", "ml", "kn", "te")})
        items.append({
            "id": item_id,
            "name": name,
            "category": category,
            "regions": region_list,
            "aliases": [a.strip().lower() for a in aliases.split(",") if a.strip()] + [name.lower()],
            "regional_names": regional,
            "meal_types": [MEALS[m] for m in meals.split(",")],
            "serving_unit": unit,
            "serving_grams": float(grams),
            "calories": float(kcal),
            "protein_g": float(protein),
            "carbs_g": float(carbs),
            "fat_g": float(fat),
            "fibre_g": float(fibre),
            "source": SOURCE,
            "source_url": "https://www.nin.res.in/",
            "confidence": "estimate",
            "recipe": recipe,
            "image": None,
        })
    return items


if __name__ == "__main__":
    data = build()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"Wrote {len(data)} foods to {OUT}")
