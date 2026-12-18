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
