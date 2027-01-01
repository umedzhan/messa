package uz.messa.app

/** README rasmlari uchun to'qima chatlarning inglizcha va tojikcha matni (kalit - o'zbekchasi). */
internal val WORDS: Map<String, Map<String, String>> = run {
    val rows = """
Jasur Aliyev|Jasur Aliyev|Ҷасур Алиев
Dilnoza Karimova|Dilnoza Karimova|Дилноза Каримова
Sardor|Sardor|Сардор
Madina Yusupova|Madina Yusupova|Мадина Юсупова
Bobur Toshmatov|Bobur Toshmatov|Бобур Тошматов
Kamola|Kamola|Камола
Mahalla futbol jamoasi|Neighbourhood football|Футболи маҳалла
Kun yangiliklari|Daily news|Хабарҳои рӯз
Ob-havo Bot|Weather Bot|Боти обу ҳаво
Sinfdoshlar 2014|Classmates 2014|Ҳамсинфон 2014
Oila|Family|Оила
Ish|Work|Кор
Kanallar|Channels|Каналҳо
Bozorlik: non, sut, tuxum|Groceries: bread, milk, eggs|Харид: нон, шир, тухм
Yaxshi, ertaga soat 10 da ko'rishamiz|Great, see you tomorrow at 10|Хуб, пагоҳ соати 10 вомехӯрем
Kim keladi? Bizga yana ikki kishi kerak bo'lyapti|Who's coming? We still need two more players|Кӣ меояд? Ба мо боз ду нафар лозим
Ertaga poytaxtda havo ochiq bo'ladi, harorat 6 darajagacha ko'tariladi|Clear skies in the capital tomorrow, up to 6 degrees|Пагоҳ дар пойтахт ҳаво соф, то 6 дараҷа гарм мешавад
Hujjatlarni pochtangga yubordim|I've emailed you the documents|Ҳуҷҷатҳоро ба почтаат фиристодам
Rahmat!|Thank you!|Ташаккур!
Rasmlar juda zo'r chiqibdi 🔥|The photos turned out great 🔥|Суратҳо бисёр зебо баромадаанд 🔥
Tug'ilgan kuning bilan!|Happy birthday!|Зодрӯзат муборак!
Yig'ilish shanba kuni|We're meeting on Saturday|Вохӯрӣ рӯзи шанбе
Bugun havo ochiq|Clear skies today|Имрӯз ҳаво соф аст
Assalomu alaykum hammaga!|Hi everyone!|Ассалому алайкум ба ҳама!
Shanba kuni o'yin bor, stadion 18:00 dan band qilingan|We have a game on Saturday, the pitch is booked from 18:00|Рӯзи шанбе бозӣ дорем, майдон аз соати 18:00 банд карда шуд
Men boraman. Ukam ham kelsa bo'ladimi?|I'm in. Can my brother come too?|Ман меоям. Додарам ҳам ояд, мешавад?
Albatta, kelsin|Sure, bring him|Албатта, биёяд
Formalarni men olib boraman|I'll bring the kits|Либосҳоро ман меорам
Zo'r 👏|Nice 👏|Олӣ 👏
Salom! Loyiha qanday ketyapti?|Hi! How's the project going?|Салом! Лоиҳа чӣ хел меравад?
Salom, yaxshi. Bugun dizaynni tugatdim|Hi, good. I finished the design today|Салом, нағз. Имрӯз дизайнро тамом кардам
Kod misoli:|Code sample:|Намунаи код:
Qarab chiqsang, izohlaringni kutaman|Take a look, I'd love your comments|Бубин, фикратро интизорам
Ajoyib, hoziroq ko'raman|Great, looking right now|Олӣ, ҳозир мебинам
Menga ranglar juda yoqdi. Faqat tugmalar orasidagi masofani biroz kengaytirsak, o'qish osonroq bo'lardi deb o'ylayman.|I love the colours. If we add a bit more space between the buttons, I think it will be easier to read.|Рангҳо ба ман бисёр маъқул шуданд. Фақат агар фосилаи байни тугмаҳоро каме васеъ кунем, хондан осонтар мешавад.
Kelishdik, maket: example.com/maket|Deal, mockup: example.com/maket|Хуб, макет: example.com/maket
Sog'inch|Night train|Қатори шаб
Ulug'bek|Ulugbek|Улуғбек
""".trim().lines().map { it.split('|') }
    mapOf("en" to rows.associate { it[0] to it[1] }, "tg" to rows.associate { it[0] to it[2] })
}
