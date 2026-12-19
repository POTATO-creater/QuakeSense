package com.zhenzhi.quakesense.core.network

/**
 * USGS 英文地名 → 中文的**离线词典翻译器**。
 *
 * 为什么不用在线翻译 API？
 *  - Google 免费端点实测第二次即 302 人机验证，国内网络也不可达；
 *  - MyMemory 免费额度用尽即返回警告文本；LibreTranslate 公共实例不稳定；
 *  - 在线翻译还会给刷新增加 N 次额外请求，与「减少请求」的优化方向相悖。
 *
 * 因此采用**内置词典 + 规则模板**：零网络、零额度、离线可用、结果确定可测。
 * 覆盖 USGS 地名的两类写法（取自一周 117 条真实样本）：
 *  1. `252 km SE of Masohi, Indonesia`  → `印度尼西亚 Masohi 东南 252 公里`
 *  2. `central Mid-Atlantic Ridge` / `south of the Fiji Islands` 等区域短语
 * 词典里没有的专有名词（小城市名）保留英文原文，不臆造译名。
 */
object UsgsPlaceTranslator {

    /** 方位缩写 → 中文 */
    private val DIRECTIONS = mapOf(
        "N" to "北", "S" to "南", "E" to "东", "W" to "西",
        "NE" to "东北", "NW" to "西北", "SE" to "东南", "SW" to "西南",
        "NNE" to "北偏东", "ENE" to "东偏北", "ESE" to "东偏南", "SSE" to "南偏东",
        "SSW" to "南偏西", "WSW" to "西偏南", "WNW" to "西偏北", "NNW" to "北偏西",
    )

    /** 国家 / 地区英文名 → 中文（覆盖 USGS 全球源高频出现项） */
    private val COUNTRIES = mapOf(
        "indonesia" to "印度尼西亚",
        "russia" to "俄罗斯",
        "philippines" to "菲律宾",
        "papua new guinea" to "巴布亚新几内亚",
        "mexico" to "墨西哥",
        "solomon islands" to "所罗门群岛",
        "alaska" to "阿拉斯加",
        "argentina" to "阿根廷",
        "japan" to "日本",
        "guatemala" to "危地马拉",
        "chile" to "智利",
        "tonga" to "汤加",
        "fiji" to "斐济",
        "mozambique" to "莫桑比克",
        "timor leste" to "东帝汶",
        "guam" to "关岛",
        "burma (myanmar)" to "缅甸",
        "myanmar" to "缅甸",
        "afghanistan" to "阿富汗",
        "northern mariana islands" to "北马里亚纳群岛",
        "bhutan" to "不丹",
        "wallis and futuna" to "瓦利斯和富图纳",
        "turkey" to "土耳其",
        "portugal" to "葡萄牙",
        "peru" to "秘鲁",
        "vanuatu" to "瓦努阿图",
        "kyrgyzstan" to "吉尔吉斯斯坦",
        "bolivia" to "玻利维亚",
        "greece" to "希腊",
        "china" to "中国",
        "italy" to "意大利",
        "new zealand" to "新西兰",
        "australia" to "澳大利亚",
        "united states" to "美国",
        "california" to "加利福尼亚",
        "hawaii" to "夏威夷",
        "nevada" to "内华达",
        "oklahoma" to "俄克拉何马",
        "texas" to "得克萨斯",
        "montana" to "蒙大拿",
        "puerto rico" to "波多黎各",
        "dominican republic" to "多米尼加",
        "colombia" to "哥伦比亚",
        "ecuador" to "厄瓜多尔",
        "nicaragua" to "尼加拉瓜",
        "el salvador" to "萨尔瓦多",
        "costa rica" to "哥斯达黎加",
        "panama" to "巴拿马",
        "cuba" to "古巴",
        "haiti" to "海地",
        "jamaica" to "牙买加",
        "spain" to "西班牙",
        "morocco" to "摩洛哥",
        "algeria" to "阿尔及利亚",
        "tunisia" to "突尼斯",
        "libya" to "利比亚",
        "egypt" to "埃及",
        "ethiopia" to "埃塞俄比亚",
        "tanzania" to "坦桑尼亚",
        "kenya" to "肯尼亚",
        "south africa" to "南非",
        "madagascar" to "马达加斯加",
        "iran" to "伊朗",
        "iraq" to "伊拉克",
        "pakistan" to "巴基斯坦",
        "india" to "印度",
        "nepal" to "尼泊尔",
        "bangladesh" to "孟加拉国",
        "sri lanka" to "斯里兰卡",
        "thailand" to "泰国",
        "vietnam" to "越南",
        "laos" to "老挝",
        "cambodia" to "柬埔寨",
        "malaysia" to "马来西亚",
        "singapore" to "新加坡",
        "taiwan" to "中国台湾",
        "mongolia" to "蒙古",
        "kazakhstan" to "哈萨克斯坦",
        "uzbekistan" to "乌兹别克斯坦",
        "tajikistan" to "塔吉克斯坦",
        "turkmenistan" to "土库曼斯坦",
        "azerbaijan" to "阿塞拜疆",
        "georgia" to "格鲁吉亚",
        "armenia" to "亚美尼亚",
        "romania" to "罗马尼亚",
        "bulgaria" to "保加利亚",
        "serbia" to "塞尔维亚",
        "croatia" to "克罗地亚",
        "bosnia and herzegovina" to "波黑",
        "albania" to "阿尔巴尼亚",
        "macedonia" to "北马其顿",
        "north macedonia" to "北马其顿",
        "montenegro" to "黑山",
        "slovenia" to "斯洛文尼亚",
        "austria" to "奥地利",
        "switzerland" to "瑞士",
        "france" to "法国",
        "germany" to "德国",
        "belgium" to "比利时",
        "netherlands" to "荷兰",
        "united kingdom" to "英国",
        "ireland" to "爱尔兰",
        "norway" to "挪威",
        "sweden" to "瑞典",
        "finland" to "芬兰",
        "denmark" to "丹麦",
        "iceland" to "冰岛",
        "poland" to "波兰",
        "czechia" to "捷克",
        "hungary" to "匈牙利",
        "ukraine" to "乌克兰",
        "belarus" to "白俄罗斯",
        "moldova" to "摩尔多瓦",
        "south korea" to "韩国",
        "korea" to "韩国",
        "north korea" to "朝鲜",
        "canada" to "加拿大",
        "brazil" to "巴西",
        "venezuela" to "委内瑞拉",
        "guyana" to "圭亚那",
        "suriname" to "苏里南",
        "uruguay" to "乌拉圭",
        "paraguay" to "巴拉圭",
        "south georgia and the south sandwich islands" to "南乔治亚和南桑威奇群岛",
        "south sandwich islands" to "南桑威奇群岛",
        "south sandwich islands region" to "南桑威奇群岛地区",
        "fiji islands" to "斐济群岛",
        "fiji region" to "斐济地区",
        "off the coast of" to "近海",
        "new britain" to "新不列颠",
        "new ireland" to "新爱尔兰",
        "bougainville" to "布干维尔",
        "aleutian islands" to "阿留申群岛",
        "rat islands" to "拉特群岛",
        "kuril islands" to "千岛群岛",
        "bonin islands" to "小笠原群岛",
        "mariana islands" to "马里亚纳群岛",
        "hokkaido" to "北海道",
        "honshu" to "本州",
        "kyushu" to "九州",
        "okinawa" to "冲绳",
        "sumatra" to "苏门答腊",
        "java" to "爪哇",
        "sulawesi" to "苏拉威西",
        "luzon" to "吕宋",
        "mindanao" to "棉兰老",
        "samar" to "萨马",
        "leyte" to "莱特",
        "celebes sea" to "苏拉威西海",
        "banda sea" to "班达海",
        "java sea" to "爪哇海",
        "timor sea" to "帝汶海",
        "bering sea" to "白令海",
        "tonga trench" to "汤加海沟",
        "mariana trench" to "马里亚纳海沟",
        "philippine sea" to "菲律宾海",
        "south china sea" to "南海",
        "east china sea" to "东海",
        "japan sea" to "日本海",
        "sea of okhotsk" to "鄂霍次克海",
        "pacific ocean" to "太平洋",
        "indian ocean" to "印度洋",
        "atlantic ocean" to "大西洋",
        "arctic ocean" to "北冰洋",
        "southern ocean" to "南大洋",
        "mid-atlantic ridge" to "大西洋中脊",
        "central mid-atlantic ridge" to "大西洋中脊中部",
        "mid-indian ridge" to "印度洋中脊",
        "reykjanes ridge" to "雷克雅内斯海岭",
        "carlsberg ridge" to "卡尔斯伯格海岭",
        "east pacific rise" to "东太平洋海隆",
        "alaska peninsula" to "阿拉斯加半岛",
        "kamchatka peninsula" to "堪察加半岛",
        "baja california" to "下加利福尼亚",
        "south island" to "南岛",
        "north island" to "北岛",
    )

    /** 区域短语整体翻译（优先于逐词替换） */
    private val PHRASES = listOf(
        "central mid-atlantic ridge" to "大西洋中脊中部",
        "south sandwich islands region" to "南桑威奇群岛地区",
        "south of the fiji islands" to "斐济群岛以南",
        "east of hokkaido, japan" to "日本北海道以东",
        "south of africa" to "非洲以南",
        "southeast of easter island" to "复活节岛东南",
        "east of the kuril islands" to "千岛群岛以东",
        "west of macquarie island" to "麦夸里岛以西",
        "bonin islands, japan region" to "日本小笠原群岛地区",
        "mariana islands region" to "马里亚纳群岛地区",
        "south of the fiji islands" to "斐济群岛以南",
        "rat islands, aleutian islands, alaska" to "阿拉斯加阿留申群岛拉特群岛",
        "central mid-atlantic ridge" to "大西洋中脊中部",
        "near the coast of" to "近海",
        "off the coast of" to "近海",
        "south of" to "以南",
        "north of" to "以北",
        "east of" to "以东",
        "west of" to "以西",
        "southeast of" to "东南",
        "southwest of" to "西南",
        "northeast of" to "东北",
        "northwest of" to "西北",
        "central" to "中部",
        "region" to "地区",
    )

    private val KM_DIR_OF = Regex("""^(\d+(?:\.\d+)?)\s*km\s+([NSEW]{1,3})\s+of\s+(.+)$""", RegexOption.IGNORE_CASE)

    /** 翻译一条 USGS 地名；无法翻译时原样返回，绝不抛异常。 */
    fun translate(rawPlace: String?): String {
        val place = rawPlace?.trim().orEmpty()
        if (place.isEmpty()) return "未知区域"
        return runCatching { translateInternal(place) }.getOrDefault(place)
    }

    private fun translateInternal(place: String): String {
        // 1) "252 km SE of Masohi, Indonesia"
        KM_DIR_OF.matchEntire(place)?.let { m ->
            val dist = m.groupValues[1]
            val dir = DIRECTIONS[m.groupValues[2].uppercase()] ?: m.groupValues[2]
            val rest = m.groupValues[3].trim()
            val (city, country) = splitCityCountry(rest)
            val countryZh = COUNTRIES[country.lowercase()]
            val cityText = translateTokens(city)
            val sb = StringBuilder()
            if (countryZh != null) sb.append(countryZh).append(' ')
            sb.append(cityText).append(' ').append(dir).append(' ').append(dist).append(" 公里")
            return sb.toString().trim()
        }

        // 2) 区域短语 / 逐词
        return translateTokens(place)
    }

    /** "Masohi, Indonesia" → ("Masohi", "Indonesia")；没有逗号则整体当城市 */
    private fun splitCityCountry(rest: String): Pair<String, String> {
        val idx = rest.lastIndexOf(',')
        if (idx < 0) return rest.trim() to ""
        val city = rest.substring(0, idx).trim()
        val country = rest.substring(idx + 1).trim()
        return city to country
    }

    /** 先整体匹配短语，再逐词查词典；查不到的词保留原文 */
    private fun translateTokens(text: String): String {
        val lower = text.lowercase().trim()
        if (lower.isEmpty()) return text

        // 整句精确匹配
        COUNTRIES[lower]?.let { return it }

        // 短语替换（长短语优先）
        for ((en, zh) in PHRASES.sortedByDescending { it.first.length }) {
            if (lower == en) return zh
        }

        // 逗号分隔时逐个片段翻译
        val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size > 1) {
            val translated = parts.map { translateSinglePart(it) }
            return translated.joinToString("，")
        }
        return translateSinglePart(text)
    }

    private fun translateSinglePart(part: String): String {
        val lower = part.lowercase().trim()
        COUNTRIES[lower]?.let { return it }
        PHRASES.firstOrNull { it.first == lower }?.let { return it.second }

        // "the Fiji Islands" 这类带冠词的，去掉 the 再查
        val stripped = lower.removePrefix("the ").trim()
        COUNTRIES[stripped]?.let { return it }

        // 逐词翻译：仅替换词典已知词，未知词保留原样
        val words = part.split(Regex("""\s+"""))
        val out = words.map { w ->
            val clean = w.trim('(', ')', ',', '.').lowercase()
            val translated = COUNTRIES[clean] ?: DIRECTIONS[w.uppercase()]
            if (translated != null) translated else w
        }
        // 如果整句没有任何词被翻译，返回原句
        val changed = out.zip(words).any { (t, w) -> t != w }
        return if (changed) out.joinToString(" ") else part
    }
}
