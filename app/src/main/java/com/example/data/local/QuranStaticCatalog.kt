package com.example.data.local

import com.example.data.model.ReciterInfo
import com.example.data.model.SurahMeta
import com.example.data.model.ZekrItem

object QuranStaticCatalog {

    val worldReciters: List<ReciterInfo> = listOf(
        ReciterInfo(
            id = "ar.alafasy",
            nameArabic = "مشاري راشد العفاسي",
            titleArabic = "إمام المسجد الكبير بالكويت",
            style = "مرتل خاشع",
            country = "الكويت",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.alafasy",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/128/ar.alafasy",
            qdcId = 7
        ),
        ReciterInfo(
            id = "ar.abdulbasitmurattal",
            nameArabic = "عبد الباسط عبد الصمد",
            titleArabic = "صوت مكة الذهبي",
            style = "مرتل أصيل",
            country = "مصر",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.abdulbasitmurattal",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/192/ar.abdulbasitmurattal",
            qdcId = 2
        ),
        ReciterInfo(
            id = "ar.husary",
            nameArabic = "محمود خليل الحصري",
            titleArabic = "شيخ عموم المقارئ المصرية",
            style = "المصحف المرتل المتقن",
            country = "مصر",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.husary",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/128/ar.husary",
            qdcId = 6
        ),
        ReciterInfo(
            id = "ar.minshawi",
            nameArabic = "محمد صديق المنشاوي",
            titleArabic = "الصوت الباكي الخاشع",
            style = "مرتل روحاني",
            country = "مصر",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.minshawi",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/128/ar.minshawi",
            qdcId = 9
        ),
        ReciterInfo(
            id = "ar.mahermuaiqly",
            nameArabic = "ماهر المعيقلي",
            titleArabic = "إمام وخطيب المسجد الحرام",
            style = "مرتل الحرم المكي",
            country = "السعودية",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.mahermuaiqly",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/128/ar.mahermuaiqly",
            qdcId = com.example.data.remote.RecitationTimings.MP3QURAN + 102
        ),
        ReciterInfo(
            id = "ar.abdurrahmaansudais",
            nameArabic = "عبد الرحمن السديس",
            titleArabic = "إمام وخطيب المسجد الحرام",
            style = "مرتل الحرم المكي",
            country = "السعودية",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.abdurrahmaansudais",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/192/ar.abdurrahmaansudais",
            qdcId = 3
        ),
        ReciterInfo(
            id = "ar.saoodshuraym",
            nameArabic = "سعود الشريم",
            titleArabic = "إمام المسجد الحرام سابقاً",
            style = "مرتل متقن",
            country = "السعودية",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.saoodshuraym",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/64/ar.saoodshuraym",
            qdcId = 10
        ),
        ReciterInfo(
            id = "ar.ahmedajamy",
            nameArabic = "أحمد بن علي العجمي",
            titleArabic = "تلاوة ندية مؤثرة",
            style = "مرتل ندي",
            country = "السعودية",
            surahAudioBaseUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.ahmedajamy",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/128/ar.ahmedajamy",
            qdcId = com.example.data.remote.RecitationTimings.MP3QURAN + 5
        ),
        ReciterInfo(
            id = "qdc.yasserdossari",
            nameArabic = "ياسر الدوسري",
            titleArabic = "إمام وخطيب المسجد الحرام",
            style = "مرتل الحرم المكي",
            country = "السعودية",
            surahAudioBaseUrl = "",
            ayahAudioBaseUrl = "",
            qdcId = 97
        ),
        ReciterInfo(
            id = "ar.shaatree",
            nameArabic = "أبو بكر الشاطري",
            titleArabic = "تلاوة هادئة مؤثرة",
            style = "مرتل",
            country = "السعودية",
            surahAudioBaseUrl = "",
            ayahAudioBaseUrl = "https://cdn.islamic.network/quran/audio/128/ar.shaatree",
            qdcId = 4
        ),
        ReciterInfo(
            id = "qdc.hanirifai",
            nameArabic = "هاني الرفاعي",
            titleArabic = "الصوت الشجي الخاشع",
            style = "مرتل خاشع",
            country = "السعودية",
            surahAudioBaseUrl = "",
            ayahAudioBaseUrl = "",
            qdcId = 5
        ),
        ReciterInfo(
            id = "qdc.abdulbasitmujawwad",
            nameArabic = "عبد الباسط عبد الصمد (مجوّد)",
            titleArabic = "روائع التجويد المصري",
            style = "مجوّد",
            country = "مصر",
            surahAudioBaseUrl = "",
            ayahAudioBaseUrl = "",
            qdcId = 1
        ),
        ReciterInfo(
            id = "qdc.husarymuallim",
            nameArabic = "الحصري (المصحف المعلّم)",
            titleArabic = "للتعلّم والترديد خلف الشيخ",
            style = "معلّم",
            country = "مصر",
            surahAudioBaseUrl = "",
            ayahAudioBaseUrl = "",
            qdcId = 12
        ),
        ReciterInfo(
            id = "qdc.khalifatunaiji",
            nameArabic = "خليفة الطنيجي",
            titleArabic = "تلاوة إماراتية ندية",
            style = "مرتل",
            country = "الإمارات",
            surahAudioBaseUrl = "",
            ayahAudioBaseUrl = "",
            qdcId = 161
        )
    )

    val allSurahs: List<SurahMeta> = listOf(
        SurahMeta(1, "الفاتحة", "Al-Fatihah", "مكية", 7, 1, 1),
        SurahMeta(2, "البقرة", "Al-Baqarah", "مدنية", 286, 2, 1),
        SurahMeta(3, "آل عمران", "Ali 'Imran", "مدنية", 200, 50, 3),
        SurahMeta(4, "النساء", "An-Nisa", "مدنية", 176, 77, 4),
        SurahMeta(5, "المائدة", "Al-Ma'idah", "مدنية", 120, 106, 6),
        SurahMeta(6, "الأنعام", "Al-An'am", "مكية", 165, 128, 7),
        SurahMeta(7, "الأعراف", "Al-A'raf", "مكية", 206, 151, 8),
        SurahMeta(8, "الأنفال", "Al-Anfal", "مدنية", 75, 177, 9),
        SurahMeta(9, "التوبة", "At-Tawbah", "مدنية", 129, 187, 10),
        SurahMeta(10, "يونس", "Yunus", "مكية", 109, 208, 11),
        SurahMeta(11, "هود", "Hud", "مكية", 123, 221, 11),
        SurahMeta(12, "يوسف", "Yusuf", "مكية", 111, 235, 12),
        SurahMeta(13, "الرعد", "Ar-Ra'd", "مدنية", 43, 249, 13),
        SurahMeta(14, "إبراهيم", "Ibrahim", "مكية", 52, 255, 13),
        SurahMeta(15, "الحجر", "Al-Hijr", "مكية", 99, 262, 14),
        SurahMeta(16, "النحل", "An-Nahl", "مكية", 128, 267, 14),
        SurahMeta(17, "الإسراء", "Al-Isra", "مكية", 111, 282, 15),
        SurahMeta(18, "الكهف", "Al-Kahf", "مكية", 110, 293, 15),
        SurahMeta(19, "مريم", "Maryam", "مكية", 98, 305, 16),
        SurahMeta(20, "طه", "Taha", "مكية", 135, 312, 16),
        SurahMeta(21, "الأنبياء", "Al-Anbiya", "مكية", 112, 322, 17),
        SurahMeta(22, "الحج", "Al-Hajj", "مدنية", 78, 332, 17),
        SurahMeta(23, "المؤمنون", "Al-Mu'minun", "مكية", 118, 342, 18),
        SurahMeta(24, "النور", "An-Nur", "مدنية", 64, 350, 18),
        SurahMeta(25, "الفرقان", "Al-Furqan", "مكية", 77, 359, 18),
        SurahMeta(26, "الشعراء", "Ash-Shu'ara", "مكية", 227, 367, 19),
        SurahMeta(27, "النمل", "An-Naml", "مكية", 93, 377, 19),
        SurahMeta(28, "القصص", "Al-Qasas", "مكية", 88, 385, 20),
        SurahMeta(29, "العنكبوت", "Al-'Ankabut", "مكية", 69, 396, 20),
        SurahMeta(30, "الروم", "Ar-Rum", "مكية", 60, 404, 21),
        SurahMeta(31, "لقمان", "Luqman", "مكية", 34, 411, 21),
        SurahMeta(32, "السجدة", "As-Sajdah", "مكية", 30, 415, 21),
        SurahMeta(33, "الأحزاب", "Al-Ahzab", "مدنية", 73, 418, 21),
        SurahMeta(34, "سبأ", "Saba", "مكية", 54, 428, 22),
        SurahMeta(35, "فاطر", "Fatir", "مكية", 45, 434, 22),
        SurahMeta(36, "يس", "Ya-Sin", "مكية", 83, 440, 22),
        SurahMeta(37, "الصافات", "As-Saffat", "مكية", 182, 446, 23),
        SurahMeta(38, "ص", "Sad", "مكية", 88, 453, 23),
        SurahMeta(39, "الزمر", "Az-Zumar", "مكية", 75, 458, 23),
        SurahMeta(40, "غافر", "Ghafir", "مكية", 85, 467, 24),
        SurahMeta(41, "فصلت", "Fussilat", "مكية", 54, 477, 24),
        SurahMeta(42, "الشورى", "Ash-Shuraa", "مكية", 53, 483, 25),
        SurahMeta(43, "الزخرف", "Az-Zukhruf", "مكية", 89, 489, 25),
        SurahMeta(44, "الدخان", "Ad-Dukhan", "مكية", 59, 496, 25),
        SurahMeta(45, "الجاثية", "Al-Jathiyah", "مكية", 37, 499, 25),
        SurahMeta(46, "الأحقاف", "Al-Ahqaf", "مكية", 35, 502, 26),
        SurahMeta(47, "محمد", "Muhammad", "مدنية", 38, 507, 26),
        SurahMeta(48, "الفتح", "Al-Fath", "مدنية", 29, 511, 26),
        SurahMeta(49, "الحجرات", "Al-Hujurat", "مدنية", 18, 515, 26),
        SurahMeta(50, "ق", "Qaf", "مكية", 45, 518, 26),
        SurahMeta(51, "الذاريات", "Adh-Dhariyat", "مكية", 60, 520, 26),
        SurahMeta(52, "الطور", "At-Tur", "مكية", 49, 523, 27),
        SurahMeta(53, "النجم", "An-Najm", "مكية", 62, 526, 27),
        SurahMeta(54, "القمر", "Al-Qamar", "مكية", 55, 528, 27),
        SurahMeta(55, "الرحمن", "Ar-Rahman", "مدنية", 78, 531, 27),
        SurahMeta(56, "الواقعة", "Al-Waqi'ah", "مكية", 96, 534, 27),
        SurahMeta(57, "الحديد", "Al-Hadid", "مدنية", 29, 537, 27),
        SurahMeta(58, "المجادلة", "Al-Mujadila", "مدنية", 22, 542, 28),
        SurahMeta(59, "الحشر", "Al-Hashr", "مدنية", 24, 545, 28),
        SurahMeta(60, "الممتحنة", "Al-Mumtahanah", "مدنية", 13, 549, 28),
        SurahMeta(61, "الصف", "As-Saf", "مدنية", 14, 551, 28),
        SurahMeta(62, "الجمعة", "Al-Jumu'ah", "مدنية", 11, 553, 28),
        SurahMeta(63, "المنافقون", "Al-Munafiqun", "مدنية", 11, 554, 28),
        SurahMeta(64, "التغابن", "At-Taghabun", "مدنية", 18, 556, 28),
        SurahMeta(65, "الطلاق", "At-Talaq", "مدنية", 12, 558, 28),
        SurahMeta(66, "التحريم", "At-Tahrim", "مدنية", 12, 560, 28),
        SurahMeta(67, "الملك", "Al-Mulk", "مكية", 30, 562, 29),
        SurahMeta(68, "القلم", "Al-Qalam", "مكية", 52, 564, 29),
        SurahMeta(69, "الحاقة", "Al-Haqqah", "مكية", 52, 566, 29),
        SurahMeta(70, "المعارج", "Al-Ma'arij", "مكية", 44, 568, 29),
        SurahMeta(71, "نوح", "Nuh", "مكية", 28, 570, 29),
        SurahMeta(72, "الجن", "Al-Jinn", "مكية", 28, 572, 29),
        SurahMeta(73, "المزمل", "Al-Muzzammil", "مكية", 20, 574, 29),
        SurahMeta(74, "المدثر", "Al-Muddaththir", "مكية", 56, 575, 29),
        SurahMeta(75, "القيامة", "Al-Qiyamah", "مكية", 40, 577, 29),
        SurahMeta(76, "الإنسان", "Al-Insan", "مدنية", 31, 578, 29),
        SurahMeta(77, "المرسلات", "Al-Mursalat", "مكية", 50, 580, 29),
        SurahMeta(78, "النبأ", "An-Naba", "مكية", 40, 582, 30),
        SurahMeta(79, "النازعات", "An-Nazi'at", "مكية", 46, 583, 30),
        SurahMeta(80, "عبس", "'Abasa", "مكية", 42, 585, 30),
        SurahMeta(81, "التكوير", "At-Takwir", "مكية", 29, 586, 30),
        SurahMeta(82, "الانفطار", "Al-Infitar", "مكية", 19, 587, 30),
        SurahMeta(83, "المطففين", "Al-Mutaffifin", "مكية", 36, 587, 30),
        SurahMeta(84, "الانشقاق", "Al-Inshiqaq", "مكية", 25, 589, 30),
        SurahMeta(85, "البروج", "Al-Buruj", "مكية", 22, 590, 30),
        SurahMeta(86, "الطارق", "At-Tariq", "مكية", 17, 591, 30),
        SurahMeta(87, "الأعلى", "Al-A'la", "مكية", 19, 591, 30),
        SurahMeta(88, "الغاشية", "Al-Ghashiyah", "مكية", 26, 592, 30),
        SurahMeta(89, "الفجر", "Al-Fajr", "مكية", 30, 593, 30),
        SurahMeta(90, "البلد", "Al-Balad", "مكية", 20, 594, 30),
        SurahMeta(91, "الشمس", "Ash-Shams", "مكية", 15, 595, 30),
        SurahMeta(92, "الليل", "Al-Layl", "مكية", 21, 595, 30),
        SurahMeta(93, "الضحى", "Ad-Duhaa", "مكية", 11, 596, 30),
        SurahMeta(94, "الشرح", "Ash-Sharh", "مكية", 8, 596, 30),
        SurahMeta(95, "التين", "At-Tin", "مكية", 8, 597, 30),
        SurahMeta(96, "العلق", "Al-'Alaq", "مكية", 19, 597, 30),
        SurahMeta(97, "القدر", "Al-Qadr", "مكية", 5, 598, 30),
        SurahMeta(98, "البينة", "Al-Bayyinah", "مدنية", 8, 598, 30),
        SurahMeta(99, "الزلزلة", "Az-Zalzalah", "مدنية", 8, 599, 30),
        SurahMeta(100, "العاديات", "Al-'Adiyat", "مكية", 11, 599, 30),
        SurahMeta(101, "القارعة", "Al-Qari'ah", "مكية", 11, 600, 30),
        SurahMeta(102, "التكاثر", "At-Takathur", "مكية", 8, 600, 30),
        SurahMeta(103, "العصر", "Al-'Asr", "مكية", 3, 601, 30),
        SurahMeta(104, "الهمزة", "Al-Humazah", "مكية", 9, 601, 30),
        SurahMeta(105, "الفيل", "Al-Fil", "مكية", 5, 601, 30),
        SurahMeta(106, "قريش", "Quraysh", "مكية", 4, 602, 30),
        SurahMeta(107, "الماعون", "Al-Ma'un", "مكية", 7, 602, 30),
        SurahMeta(108, "الكوثر", "Al-Kawthar", "مكية", 3, 602, 30),
        SurahMeta(109, "الكافرون", "Al-Kafirun", "مكية", 6, 603, 30),
        SurahMeta(110, "النصر", "An-Nasr", "مدنية", 3, 603, 30),
        SurahMeta(111, "المسد", "Al-Masad", "مكية", 5, 603, 30),
        SurahMeta(112, "الإخلاص", "Al-Ikhlas", "مكية", 4, 604, 30),
        SurahMeta(113, "الفلق", "Al-Falaq", "مكية", 5, 604, 30),
        SurahMeta(114, "الناس", "An-Nas", "مكية", 6, 604, 30)
    )


    val adhkarCatalog: List<ZekrItem> = listOf(
        ZekrItem(
            id = "m_1",
            category = "أذكار الصباح",
            arabicText = "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ.",
            virtue = "من قالها حين يصبح سأل الله خير هذا اليوم واستعاذ من شره.",
            targetCount = 1
        ),
        ZekrItem(
            id = "m_2",
            category = "أذكار الصباح",
            arabicText = "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ لَكَ بِذَنْبِي فَاغْفِرْ لِي فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ.",
            virtue = "سيد الاستغفار: من قالها من النهار موقناً بها فمات من يومه فهو من أهل الجنة.",
            targetCount = 1
        ),
        ZekrItem(
            id = "m_3",
            category = "أذكار الصباح",
            arabicText = "بِسْمِ اللهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ.",
            virtue = "لم يضره من الله شيء (ثلاث مرات).",
            targetCount = 3
        ),
        ZekrItem(
            id = "m_4",
            category = "أذكار الصباح",
            arabicText = "حَسْبِيَ اللهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ.",
            virtue = "من قالها حين يصبح وحين يمسي سبع مرات كفاه الله ما أهمه من أمر الدنيا والآخرة.",
            targetCount = 7
        ),
        ZekrItem(
            id = "e_1",
            category = "أذكار المساء",
            arabicText = "أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ.",
            virtue = "حفظ ووقاية وبركة في الليلة.",
            targetCount = 1
        ),
        ZekrItem(
            id = "e_2",
            category = "أذكار المساء",
            arabicText = "أَعُوذُ بِكَلِمَاتِ اللهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ.",
            virtue = "من قالها حين يمسي ثلاث مرات لم تضره حُمَة تلك الليلة.",
            targetCount = 3
        ),
        ZekrItem(
            id = "p_1",
            category = "بعد الصلاة",
            arabicText = "أَسْتَغْفِرُ اللهَ، أَسْتَغْفِرُ اللهَ، أَسْتَغْفِرُ اللهَ. اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ، تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ.",
            virtue = "سنة النبي ﷺ عقب السلام من الصلاة المفروضة مباشرة.",
            targetCount = 1
        ),
        ZekrItem(
            id = "p_2",
            category = "بعد الصلاة",
            arabicText = "سُبْحَانَ اللهِ وَبِحَمْدِهِ، سُبْحَانَ اللهِ الْعَظِيمِ.",
            virtue = "كلمتان خفيفتان على اللسان، ثقيلتان في الميزان، حبيبتان إلى الرحمن.",
            targetCount = 33
        ),
        ZekrItem(
            id = "t_1",
            category = "تسبيح واستغفار",
            arabicText = "سُبْحَانَ اللهِ وَبِحَمْدِهِ",
            virtue = "من قالها في يوم مائة مرة حُطَّت خطاياه وإن كانت مثل زبد البحر.",
            targetCount = 100
        ),
        ZekrItem(
            id = "t_2",
            category = "تسبيح واستغفار",
            arabicText = "اللَّهُمَّ صَلِّ وَسَلِّمْ وَبَارِكْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
            virtue = "من صلى عليّ صلاة صلى الله عليه بها عشراً.",
            targetCount = 10
        ),
        ZekrItem(
            id = "t_3",
            category = "تسبيح واستغفار",
            arabicText = "أَسْتَغْفِرُ اللهَ الْعَظِيمَ الَّذِي لَا إِلَهَ إِلَّا هُوَ الْحَيَّ الْقَيُّومَ وَأَتُوبُ إِلَيْهِ",
            virtue = "غفران الذنوب وتفريج الكروب وسعة الرزق.",
            targetCount = 100
        ),
        ZekrItem(
            id = "t_4",
            category = "تسبيح واستغفار",
            arabicText = "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللهِ الْعَلِيِّ الْعَظِيمِ",
            virtue = "كنز من كنوز الجنة ودواء من تسعة وتسعين داءً أيسرها الهم.",
            targetCount = 33
        ),
        ZekrItem(
            id = "s_1",
            category = "أذكار النوم والاستيقاظ",
            arabicText = "بِاسْمِكَ رَبِّي وَضَعْتُ جَنْبِي، وَبِكَ أَرْفَعُهُ، فَإِنْ أَمْسَكْتَ نَفْسِي فَارْحَمْهَا، وَإِنْ أَرْسَلْتَهَا فَاحْفَظْهَا بِمَا تَحْفَظُ بِهِ عِبَادَكَ الصَّالِحِينَ.",
            virtue = "يقال عند وضع الجنب على الفراش للنوم.",
            targetCount = 1
        ),
        ZekrItem(
            id = "s_2",
            category = "أذكار النوم والاستيقاظ",
            arabicText = "الْحَمْدُ لِلَّهِ الَّذِي أَحْيَانَا بَعْدَ مَا أَمَاتَنَا وَإِلَيْهِ النُّشُورُ.",
            virtue = "ذكر الاستيقاظ من النوم شكراً لله على نعمة الحياة.",
            targetCount = 1
        )
    )

    val dailyDhikrChecklist: List<Pair<String, String>> = listOf(
        "wird_morning" to "أذكار الصباح كاملة",
        "wird_evening" to "أذكار المساء كاملة",
        "wird_prayer" to "الأذكار عقب الصلوات الخمس",
        "wird_istighfar" to "الاستغفار (١٠٠ مرة يومياً)",
        "wird_salawat" to "الصلاة على النبي ﷺ (١٠٠ مرة)",
        "wird_kursi" to "قراءة آية الكرسي بعد كل صلاة وعند النوم",
        "wird_mulk" to "قراءة سورة الملك قبل النوم (المنجية)",
        "wird_dua_creator" to "الدعاء لصاحب الفكرة والعمل (AhmedSoliman)"
    )

    data class City(
        val nameArabic: String,
        val latitude: Double,
        val longitude: Double,
        val countryCode: String,
        val timeZoneId: String
    )

    val supportedCities: List<City> = listOf(
        City("القاهرة", 30.0444, 31.2357, "EG", "Africa/Cairo"),
        City("الإسكندرية", 31.2001, 29.9187, "EG", "Africa/Cairo"),
        City("أسيوط", 27.1809, 31.1837, "EG", "Africa/Cairo"),
        City("أسوان", 24.0889, 32.8998, "EG", "Africa/Cairo"),
        City("مكة المكرمة", 21.4225, 39.8262, "SA", "Asia/Riyadh"),
        City("المدينة المنورة", 24.4686, 39.6142, "SA", "Asia/Riyadh"),
        City("الرياض", 24.7136, 46.6753, "SA", "Asia/Riyadh"),
        City("جدة", 21.5433, 39.1728, "SA", "Asia/Riyadh"),
        City("دبي", 25.2048, 55.2708, "AE", "Asia/Dubai"),
        City("أبوظبي", 24.4539, 54.3773, "AE", "Asia/Dubai"),
        City("الكويت", 29.3759, 47.9774, "KW", "Asia/Kuwait"),
        City("الدوحة", 25.2854, 51.5310, "QA", "Asia/Qatar"),
        City("المنامة", 26.2285, 50.5860, "BH", "Asia/Bahrain"),
        City("مسقط", 23.5880, 58.3829, "OM", "Asia/Muscat"),
        City("عمّان", 31.9454, 35.9284, "JO", "Asia/Amman"),
        City("القدس", 31.7683, 35.2137, "PS", "Asia/Jerusalem"),
        City("بيروت", 33.8938, 35.5018, "LB", "Asia/Beirut"),
        City("دمشق", 33.5138, 36.2765, "SY", "Asia/Damascus"),
        City("بغداد", 33.3152, 44.3661, "IQ", "Asia/Baghdad"),
        City("الخرطوم", 15.5007, 32.5599, "SD", "Africa/Khartoum"),
        City("طرابلس", 32.8872, 13.1913, "LY", "Africa/Tripoli"),
        City("تونس", 36.8065, 10.1815, "TN", "Africa/Tunis"),
        City("الجزائر", 36.7538, 3.0588, "DZ", "Africa/Algiers"),
        City("الرباط", 34.0209, -6.8416, "MA", "Africa/Casablanca"),
        City("الدار البيضاء", 33.5731, -7.5898, "MA", "Africa/Casablanca"),
        City("إسطنبول", 41.0082, 28.9784, "TR", "Europe/Istanbul"),
        City("كوالالمبور", 3.1390, 101.6869, "MY", "Asia/Kuala_Lumpur"),
        City("جاكرتا", -6.2088, 106.8456, "ID", "Asia/Jakarta"),
        City("كراتشي", 24.8607, 67.0011, "PK", "Asia/Karachi"),
        City("لندن", 51.5074, -0.1278, "GB", "Europe/London"),
        City("باريس", 48.8566, 2.3522, "FR", "Europe/Paris"),
        City("برلين", 52.5200, 13.4050, "DE", "Europe/Berlin"),
        City("نيويورك", 40.7128, -74.0060, "US", "America/New_York"),
        City("تورونتو", 43.6532, -79.3832, "CA", "America/Toronto")
    )
}
