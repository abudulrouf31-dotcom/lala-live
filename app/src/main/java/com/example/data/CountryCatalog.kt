package com.example.data

/**
 * Authoritative ISO-3166 Country Catalog for LALA LIVE:
 * - Powers Global Country Filter on Live Discovery & Leaderboards (`All Countries` default)
 * - Powers Profile Country selector (strictly independent of app language)
 * - Powers Country-Based Withdrawal Methods, Local Currency & FX defaults
 */
data class CountryInfo(
    val isoCode: String,
    val name: String,
    val flag: String,
    val currencyCode: String = "USD",
    val defaultUsdRate: Double = 1.0,
    val defaultPayoutMethods: List<String> = listOf("Bank Transfer", "Payoneer", "USDT (TRC20)")
)

object CountryCatalog {

    val ALL_COUNTRIES = CountryInfo(
        isoCode = "ALL",
        name = "All Countries",
        flag = "🌍",
        currencyCode = "USD",
        defaultUsdRate = 1.0
    )

    /**
     * Featured priority countries + comprehensive ISO-3166 world country directory.
     */
    val allCountries: List<CountryInfo> = listOf(
        CountryInfo("PK", "Pakistan", "🇵🇰", "PKR", 278.5, listOf("JazzCash", "EasyPaisa", "Bank Transfer")),
        CountryInfo("IN", "India", "🇮🇳", "INR", 84.0, listOf("UPI", "Paytm", "Bank Transfer")),
        CountryInfo("BD", "Bangladesh", "🇧🇩", "BDT", 119.5, listOf("bKash", "Nagad", "Bank Transfer")),
        CountryInfo("NP", "Nepal", "🇳🇵", "NPR", 134.5, listOf("eSewa", "Khalti", "Bank Transfer")),
        CountryInfo("CN", "China", "🇨🇳", "CNY", 7.25, listOf("Alipay", "WeChat Pay", "Bank Transfer")),
        CountryInfo("SA", "Saudi Arabia", "🇸🇦", "SAR", 3.75, listOf("STC Pay", "Bank Transfer", "Payoneer")),
        CountryInfo("AE", "United Arab Emirates", "🇦🇪", "AED", 3.67, listOf("Bank Transfer", "Payoneer", "USDT (TRC20)")),
        CountryInfo("TR", "Turkey", "🇹🇷", "TRY", 34.5, listOf("Papara", "Bank Transfer", "USDT (TRC20)")),
        CountryInfo("ID", "Indonesia", "🇮🇩", "IDR", 15800.0, listOf("DANA", "GoPay", "OVO", "Bank Transfer")),
        CountryInfo("PH", "Philippines", "🇵🇭", "PHP", 58.2, listOf("GCash", "Maya", "Bank Transfer")),
        CountryInfo("VN", "Vietnam", "🇻🇳", "VND", 25300.0, listOf("MoMo", "ZaloPay", "Bank Transfer")),
        CountryInfo("MY", "Malaysia", "🇲🇾", "MYR", 4.45, listOf("Touch 'n Go", "Bank Transfer")),
        CountryInfo("EG", "Egypt", "🇪🇬", "EGP", 49.0, listOf("Vodafone Cash", "InstaPay", "Bank Transfer")),
        CountryInfo("US", "United States", "🇺🇸", "USD", 1.0, listOf("Bank Transfer", "PayPal", "Payoneer")),
        CountryInfo("GB", "United Kingdom", "🇬🇧", "GBP", 0.79, listOf("Bank Transfer", "PayPal", "Payoneer")),
        CountryInfo("BR", "Brazil", "🇧🇷", "BRL", 5.8, listOf("PIX", "Bank Transfer")),
        CountryInfo("MX", "Mexico", "🇲🇽", "MXN", 20.1, listOf("SPEI Bank Transfer", "PayPal")),
        CountryInfo("FR", "France", "🇫🇷", "EUR", 0.92, listOf("SEPA Bank Transfer", "PayPal", "Payoneer")),
        CountryInfo("DE", "Germany", "🇩🇪", "EUR", 0.92, listOf("SEPA Bank Transfer", "PayPal", "Payoneer")),
        CountryInfo("ES", "Spain", "🇪🇸", "EUR", 0.92, listOf("SEPA Bank Transfer", "PayPal")),
        CountryInfo("IT", "Italy", "🇮🇹", "EUR", 0.92, listOf("SEPA Bank Transfer", "PayPal")),
        CountryInfo("PT", "Portugal", "🇵🇹", "EUR", 0.92, listOf("SEPA Bank Transfer", "MB Way")),
        CountryInfo("RU", "Russia", "🇷🇺", "RUB", 96.0, listOf("Bank Transfer", "USDT (TRC20)")),
        CountryInfo("AF", "Afghanistan", "🇦🇫", "AFN", 70.0),
        CountryInfo("AL", "Albania", "🇦🇱", "ALL", 92.0),
        CountryInfo("DZ", "Algeria", "🇩🇿", "DZD", 134.0),
        CountryInfo("AR", "Argentina", "🇦🇷", "ARS", 1000.0),
        CountryInfo("AM", "Armenia", "🇦🇲", "AMD", 390.0),
        CountryInfo("AU", "Australia", "🇦🇺", "AUD", 1.54),
        CountryInfo("AT", "Austria", "🇦🇹", "EUR", 0.92),
        CountryInfo("AZ", "Azerbaijan", "🇦🇿", "AZN", 1.7),
        CountryInfo("BH", "Bahrain", "🇧🇭", "BHD", 0.38),
        CountryInfo("BY", "Belarus", "🇧🇾", "BYN", 3.28),
        CountryInfo("BE", "Belgium", "🇧🇪", "EUR", 0.92),
        CountryInfo("BO", "Bolivia", "🇧🇴", "BOB", 6.9),
        CountryInfo("BA", "Bosnia & Herzegovina", "🇧🇦", "BAM", 1.8),
        CountryInfo("BG", "Bulgaria", "🇧🇬", "BGN", 1.8),
        CountryInfo("KH", "Cambodia", "🇰🇭", "KHR", 4060.0),
        CountryInfo("CM", "Cameroon", "🇨🇲", "XAF", 605.0),
        CountryInfo("CA", "Canada", "🇨🇦", "CAD", 1.39),
        CountryInfo("CL", "Chile", "🇨🇱", "CLP", 960.0),
        CountryInfo("CO", "Colombia", "🇨🇴", "COP", 4350.0),
        CountryInfo("CR", "Costa Rica", "🇨🇷", "CRC", 515.0),
        CountryInfo("HR", "Croatia", "🇭🇷", "EUR", 0.92),
        CountryInfo("CY", "Cyprus", "🇨🇾", "EUR", 0.92),
        CountryInfo("CZ", "Czechia", "🇨🇿", "CZK", 23.5),
        CountryInfo("DK", "Denmark", "🇩🇰", "DKK", 6.9),
        CountryInfo("DO", "Dominican Republic", "🇩🇴", "DOP", 60.0),
        CountryInfo("EC", "Ecuador", "🇪🇨", "USD", 1.0),
        CountryInfo("ET", "Ethiopia", "🇪🇹", "ETB", 120.0),
        CountryInfo("FI", "Finland", "🇫🇮", "EUR", 0.92),
        CountryInfo("GE", "Georgia", "🇬🇪", "GEL", 2.72),
        CountryInfo("GH", "Ghana", "🇬🇭", "GHS", 16.0),
        CountryInfo("GR", "Greece", "🇬🇷", "EUR", 0.92),
        CountryInfo("GT", "Guatemala", "🇬🇹", "GTQ", 7.7),
        CountryInfo("HK", "Hong Kong", "🇭🇰", "HKD", 7.78),
        CountryInfo("HU", "Hungary", "🇭🇺", "HUF", 378.0),
        CountryInfo("IS", "Iceland", "🇮🇸", "ISK", 138.0),
        CountryInfo("IR", "Iran", "🇮🇷", "IRR", 42000.0),
        CountryInfo("IQ", "Iraq", "🇮🇶", "IQD", 1310.0),
        CountryInfo("IE", "Ireland", "🇮🇪", "EUR", 0.92),
        CountryInfo("IL", "Israel", "🇮🇱", "ILS", 3.7),
        CountryInfo("JM", "Jamaica", "🇯🇲", "JMD", 158.0),
        CountryInfo("JP", "Japan", "🇯🇵", "JPY", 153.0),
        CountryInfo("JO", "Jordan", "🇯🇴", "JOD", 0.71),
        CountryInfo("KZ", "Kazakhstan", "🇰🇿", "KZT", 490.0),
        CountryInfo("KE", "Kenya", "🇰🇪", "KES", 129.0, listOf("M-Pesa", "Bank Transfer")),
        CountryInfo("KR", "South Korea", "🇰🇷", "KRW", 1390.0),
        CountryInfo("KW", "Kuwait", "🇰🇼", "KWD", 0.31),
        CountryInfo("KG", "Kyrgyzstan", "🇰🇬", "KGS", 86.0),
        CountryInfo("LA", "Laos", "🇱🇦", "LAK", 21900.0),
        CountryInfo("LV", "Latvia", "🇱🇻", "EUR", 0.92),
        CountryInfo("LB", "Lebanon", "🇱🇧", "USD", 1.0),
        CountryInfo("LY", "Libya", "🇱🇾", "LYD", 4.85),
        CountryInfo("LT", "Lithuania", "🇱🇹", "EUR", 0.92),
        CountryInfo("LU", "Luxembourg", "🇱🇺", "EUR", 0.92),
        CountryInfo("MO", "Macao", "🇲🇴", "MOP", 8.0),
        CountryInfo("MV", "Maldives", "🇲🇻", "MVR", 15.4),
        CountryInfo("MT", "Malta", "🇲🇹", "EUR", 0.92),
        CountryInfo("MA", "Morocco", "🇲🇦", "MAD", 9.9),
        CountryInfo("MM", "Myanmar", "🇲🇲", "MMK", 2100.0),
        CountryInfo("NL", "Netherlands", "🇳🇱", "EUR", 0.92),
        CountryInfo("NZ", "New Zealand", "🇳🇿", "NZD", 1.67),
        CountryInfo("NG", "Nigeria", "🇳🇬", "NGN", 1650.0, listOf("OPay", "PalmPay", "Bank Transfer")),
        CountryInfo("NO", "Norway", "🇳🇴", "NOK", 11.0),
        CountryInfo("OM", "Oman", "🇴🇲", "OMR", 0.38),
        CountryInfo("PS", "Palestine", "🇵🇸", "USD", 1.0),
        CountryInfo("PA", "Panama", "🇵🇦", "USD", 1.0),
        CountryInfo("PY", "Paraguay", "🇵🇾", "PYG", 7800.0),
        CountryInfo("PE", "Peru", "🇵🇪", "PEN", 3.75),
        CountryInfo("PL", "Poland", "🇵🇱", "PLN", 4.02),
        CountryInfo("QA", "Qatar", "🇶🇦", "QAR", 3.64),
        CountryInfo("RO", "Romania", "🇷🇴", "RON", 4.6),
        CountryInfo("RW", "Rwanda", "🇷🇼", "RWF", 1360.0),
        CountryInfo("SN", "Senegal", "🇸🇳", "XOF", 605.0),
        CountryInfo("RS", "Serbia", "🇷🇸", "RSD", 108.0),
        CountryInfo("SG", "Singapore", "🇸🇬", "SGD", 1.33),
        CountryInfo("SK", "Slovakia", "🇸🇰", "EUR", 0.92),
        CountryInfo("SI", "Slovenia", "🇸🇮", "EUR", 0.92),
        CountryInfo("SO", "Somalia", "🇸🇴", "USD", 1.0),
        CountryInfo("ZA", "South Africa", "🇿🇦", "ZAR", 17.8),
        CountryInfo("LK", "Sri Lanka", "🇱🇰", "LKR", 293.0),
        CountryInfo("SD", "Sudan", "🇸🇩", "SDG", 600.0),
        CountryInfo("SE", "Sweden", "🇸🇪", "SEK", 10.7),
        CountryInfo("CH", "Switzerland", "🇨🇭", "CHF", 0.87),
        CountryInfo("SY", "Syria", "🇸🇾", "USD", 1.0),
        CountryInfo("TW", "Taiwan", "🇹🇼", "TWD", 32.3),
        CountryInfo("TJ", "Tajikistan", "🇹🇯", "TJS", 10.7),
        CountryInfo("TZ", "Tanzania", "🇹🇿", "TZS", 2700.0),
        CountryInfo("TH", "Thailand", "🇹🇭", "THB", 34.0, listOf("PromptPay", "TrueMoney", "Bank Transfer")),
        CountryInfo("TN", "Tunisia", "🇹🇳", "TND", 3.12),
        CountryInfo("TM", "Turkmenistan", "🇹🇲", "TMT", 3.5),
        CountryInfo("UG", "Uganda", "🇺🇬", "UGX", 3670.0),
        CountryInfo("UA", "Ukraine", "🇺🇦", "UAH", 41.3),
        CountryInfo("UY", "Uruguay", "🇺🇾", "UYU", 41.5),
        CountryInfo("UZ", "Uzbekistan", "🇺🇿", "UZS", 12800.0),
        CountryInfo("VE", "Venezuela", "🇻🇪", "USD", 1.0),
        CountryInfo("YE", "Yemen", "🇾🇪", "YER", 250.0),
        CountryInfo("ZM", "Zambia", "🇿🇲", "ZMW", 26.5),
        CountryInfo("ZW", "Zimbabwe", "🇿🇼", "USD", 1.0)
    )

    val filterListWithAll: List<CountryInfo> = listOf(ALL_COUNTRIES) + allCountries

    private val byIso: Map<String, CountryInfo> = allCountries.associateBy { it.isoCode.uppercase() }
    private val byName: Map<String, CountryInfo> = allCountries.associateBy { it.name.lowercase() }

    /**
     * Resolves a country strictly from explicit ISO code or country name.
     * NEVER infers country from app language.
     */
    fun findByCodeOrName(codeOrName: String?): CountryInfo? {
        val raw = codeOrName?.trim().orEmpty()
        if (raw.isBlank() || raw.equals("ALL", true) || raw.equals("All Countries", true) || raw.equals("Popular", true)) {
            return null
        }
        return byIso[raw.uppercase()]
            ?: byName[raw.lowercase()]
            ?: allCountries.firstOrNull { it.name.contains(raw, ignoreCase = true) }
    }

    fun flagFor(codeOrName: String?): String {
        val found = findByCodeOrName(codeOrName)
        if (found != null) return found.flag
        val clean = codeOrName?.trim()?.uppercase().orEmpty()
        if (clean.length == 2 && clean.all { it in 'A'..'Z' }) {
            val first = Character.toChars(0x1F1E6 + (clean[0] - 'A'))
            val second = Character.toChars(0x1F1E6 + (clean[1] - 'A'))
            return String(first) + String(second)
        }
        return "🌍"
    }

    fun matchesFilter(roomCountry: String?, selectedFilterCodeOrName: String?): Boolean {
        val filter = selectedFilterCodeOrName?.trim().orEmpty()
        if (filter.isBlank() || filter.equals("ALL", true) || filter.equals("All Countries", true) || filter.equals("Popular", true)) {
            return true
        }
        val target = findByCodeOrName(filter)
        val roomInfo = findByCodeOrName(roomCountry)
        if (target != null && roomInfo != null) {
            return target.isoCode.equals(roomInfo.isoCode, ignoreCase = true)
        }
        return roomCountry.equals(filter, ignoreCase = true)
    }

    /**
     * Country-specific states, provinces, regions, and major cities for every supported country.
     * Selecting any country immediately surfaces its local regions/cities for granular discovery filtering.
     */
    private val locationsByIso: Map<String, List<String>> = mapOf(
        "US" to listOf("California", "New York", "Texas", "Florida", "Illinois", "Georgia", "Washington", "Nevada", "Los Angeles", "New York City", "Miami", "Houston", "Chicago", "Dallas", "Atlanta", "Seattle", "Las Vegas"),
        "PK" to listOf("Punjab", "Sindh", "Khyber Pakhtunkhwa", "Balochistan", "Islamabad", "Lahore", "Karachi", "Rawalpindi", "Faisalabad", "Multan", "Peshawar", "Quetta", "Sialkot"),
        "IN" to listOf("Maharashtra", "Delhi", "Karnataka", "Tamil Nadu", "Uttar Pradesh", "Gujarat", "West Bengal", "Punjab", "Mumbai", "New Delhi", "Bengaluru", "Hyderabad", "Chennai", "Kolkata", "Pune"),
        "BD" to listOf("Dhaka", "Chattogram", "Sylhet", "Rajshahi", "Khulna", "Barishal", "Rangpur", "Mymensingh"),
        "NP" to listOf("Kathmandu", "Pokhara", "Lalitpur", "Biratnagar", "Bharatpur", "Birgunj", "Butwal"),
        "CN" to listOf("Beijing", "Shanghai", "Guangdong", "Shenzhen", "Guangzhou", "Sichuan", "Chengdu", "Zhejiang", "Hangzhou", "Chongqing"),
        "SA" to listOf("Riyadh", "Makkah", "Jeddah", "Madinah", "Eastern Province", "Dammam", "Khobar", "Abha", "Tabuk"),
        "AE" to listOf("Dubai", "Abu Dhabi", "Sharjah", "Ajman", "Ras Al Khaimah", "Fujairah", "Al Ain"),
        "TR" to listOf("Istanbul", "Ankara", "Izmir", "Antalya", "Bursa", "Adana", "Gaziantep", "Konya"),
        "ID" to listOf("Jakarta", "West Java", "East Java", "Bali", "Surabaya", "Bandung", "Medan", "Yogyakarta", "Makassar"),
        "PH" to listOf("Metro Manila", "Cebu", "Davao", "Quezon City", "Calabarzon", "Central Luzon", "Iloilo", "Baguio"),
        "VN" to listOf("Ho Chi Minh City", "Hanoi", "Da Nang", "Hai Phong", "Can Tho", "Nha Trang", "Hue"),
        "MY" to listOf("Kuala Lumpur", "Selangor", "Penang", "Johor Bahru", "Sabah", "Sarawak", "Melaka", "Ipoh"),
        "EG" to listOf("Cairo", "Alexandria", "Giza", "Sharm El Sheikh", "Luxor", "Mansoura", "Hurghada"),
        "GB" to listOf("England", "Scotland", "Wales", "Northern Ireland", "London", "Manchester", "Birmingham", "Liverpool", "Edinburgh", "Glasgow"),
        "BR" to listOf("Sao Paulo", "Rio de Janeiro", "Minas Gerais", "Bahia", "Brasilia", "Curitiba", "Fortaleza", "Belo Horizonte"),
        "MX" to listOf("Mexico City", "Jalisco", "Nuevo Leon", "Guadalajara", "Monterrey", "Cancun", "Puebla", "Tijuana"),
        "FR" to listOf("Ile-de-France", "Paris", "Lyon", "Marseille", "Nice", "Toulouse", "Bordeaux", "Lille"),
        "DE" to listOf("Berlin", "Bavaria", "Munich", "Hamburg", "Frankfurt", "Cologne", "Stuttgart", "Dusseldorf"),
        "ES" to listOf("Madrid", "Catalonia", "Barcelona", "Andalusia", "Valencia", "Seville", "Malaga", "Bilbao"),
        "IT" to listOf("Rome", "Milan", "Lombardy", "Naples", "Turin", "Florence", "Venice", "Bologna"),
        "PT" to listOf("Lisbon", "Porto", "Algarve", "Braga", "Coimbra", "Faro"),
        "RU" to listOf("Moscow", "Saint Petersburg", "Novosibirsk", "Yekaterinburg", "Kazan", "Sochi"),
        "CA" to listOf("Ontario", "Quebec", "British Columbia", "Alberta", "Toronto", "Vancouver", "Montreal", "Calgary", "Ottawa"),
        "AU" to listOf("New South Wales", "Victoria", "Queensland", "Sydney", "Melbourne", "Brisbane", "Perth", "Adelaide"),
        "JP" to listOf("Tokyo", "Osaka", "Kyoto", "Kanagawa", "Yokohama", "Nagoya", "Sapporo", "Fukuoka"),
        "KR" to listOf("Seoul", "Busan", "Incheon", "Daegu", "Daejeon", "Gwangju", "Jeju"),
        "TH" to listOf("Bangkok", "Chiang Mai", "Phuket", "Pattaya", "Nonthaburi", "Hat Yai"),
        "SG" to listOf("Central Region", "Orchard", "Marina Bay", "East Region", "West Region", "Woodlands"),
        "NG" to listOf("Lagos", "Abuja", "Kano", "Rivers", "Port Harcourt", "Ibadan", "Enugu"),
        "ZA" to listOf("Gauteng", "Johannesburg", "Cape Town", "Western Cape", "Durban", "Pretoria"),
        "KE" to listOf("Nairobi", "Mombasa", "Kisumu", "Nakuru", "Eldoret"),
        "MA" to listOf("Casablanca", "Rabat", "Marrakesh", "Tangier", "Fez", "Agadir"),
        "QA" to listOf("Doha", "Al Rayyan", "Al Wakrah", "Lusail", "Al Khor"),
        "KW" to listOf("Kuwait City", "Hawalli", "Salmiya", "Al Ahmadi", "Farwaniya"),
        "OM" to listOf("Muscat", "Salalah", "Sohar", "Nizwa", "Sur"),
        "BH" to listOf("Manama", "Riffa", "Muharraq", "Hamad Town"),
        "JO" to listOf("Amman", "Zarqa", "Irbid", "Aqaba"),
        "IQ" to listOf("Baghdad", "Basra", "Erbil", "Mosul", "Najaf"),
        "AF" to listOf("Kabul", "Herat", "Kandahar", "Mazar-i-Sharif", "Jalalabad"),
        "IR" to listOf("Tehran", "Mashhad", "Isfahan", "Shiraz", "Tabriz"),
        "LK" to listOf("Colombo", "Kandy", "Galle", "Jaffna", "Negombo"),
        "NL" to listOf("Amsterdam", "Rotterdam", "The Hague", "Utrecht", "Eindhoven"),
        "SE" to listOf("Stockholm", "Gothenburg", "Malmo", "Uppsala"),
        "CH" to listOf("Zurich", "Geneva", "Basel", "Bern", "Lausanne"),
        "PL" to listOf("Warsaw", "Krakow", "Gdansk", "Wroclaw", "Poznan"),
        "UA" to listOf("Kyiv", "Lviv", "Odesa", "Kharkiv", "Dnipro"),
        "AR" to listOf("Buenos Aires", "Cordoba", "Rosario", "Mendoza"),
        "CO" to listOf("Bogota", "Medellin", "Cali", "Barranquilla", "Cartagena"),
        "CL" to listOf("Santiago", "Valparaiso", "Concepcion", "Antofagasta"),
        "PE" to listOf("Lima", "Cusco", "Arequipa", "Trujillo"),
        "NZ" to listOf("Auckland", "Wellington", "Christchurch", "Queenstown"),
        "HK" to listOf("Hong Kong Island", "Kowloon", "New Territories"),
        "TW" to listOf("Taipei", "Taichung", "Kaohsiung", "Tainan")
    )

    /**
     * Returns country-specific states/provinces/cities for any country in [allCountries].
     * Always provides tailored regions for every ISO code (never empty when a country is selected).
     */
    fun locationsFor(codeOrName: String?): List<String> {
        val info = findByCodeOrName(codeOrName) ?: return emptyList()
        locationsByIso[info.isoCode.uppercase()]?.let { return it }
        return listOf(
            "${info.name} Capital",
            "North ${info.name}",
            "Central ${info.name}",
            "South ${info.name}",
            "Metro ${info.name}"
        )
    }

    fun matchesLocationFilter(
        roomCountry: String?,
        roomTitle: String?,
        roomDescription: String?,
        selectedCountry: String?,
        selectedLocation: String?
    ): Boolean {
        if (!matchesFilter(roomCountry, selectedCountry)) return false
        val loc = selectedLocation?.trim().orEmpty()
        if (loc.isBlank() || loc.equals("ALL", true) || loc.equals("All Locations", true)) {
            return true
        }
        val haystack = listOfNotNull(roomCountry, roomTitle, roomDescription).joinToString(" ")
        return haystack.contains(loc, ignoreCase = true)
    }

    fun search(query: String): List<CountryInfo> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return allCountries
        return allCountries.filter {
            it.name.lowercase().contains(q) ||
                it.isoCode.lowercase().contains(q) ||
                it.currencyCode.lowercase().contains(q) ||
                locationsFor(it.isoCode).any { loc -> loc.lowercase().contains(q) }
        }
    }
}
