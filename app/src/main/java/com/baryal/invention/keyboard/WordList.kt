package com.baryal.invention.keyboard

/** Small built-in dictionary for suggestions. Nothing you type is saved or learned. */
object WordList {
    private const val RAW = """
the be to of and a in that have i it for not on with he as you do at this but his by from they we say her she or an will my one all would there their what so up out if about who get which go me when make can like time no just him know take people into year your good some could them see other than then now look only come its over think also back after use two how our work first well way even new want because any these give day most us is was are been has had were said did made went got
yes yeah ok okay lol lmao bro bruh gonna wanna gotta thanks thank please sorry hey hi hello bye love miss hope need sure maybe really very much more great nice cool fine right wrong today tomorrow tonight yesterday morning night week weekend later soon always never still already again here where why how what's that's it's don't can't won't didn't doesn't isn't wasn't i'm i've i'll you're they're we're let's
home school class work job game games play playing played phone call text message send sent check checking going coming doing being having getting making taking trying looking talking thinking waiting watching eating sleeping working
friend friends family mom dad brother sister baby guy guys girl boy man woman kids team
happy sad funny crazy tired hungry ready busy free late early fast slow big small little long short old young best better worst bad hard easy real true same different next last whole own few many every each both
food lunch dinner breakfast water coffee pizza chicken money car house room place city world music movie video picture photo song show party birthday christmas holiday
something nothing anything everything someone anyone everyone somewhere anywhere everywhere
should might must shall may cannot about above across after again against along around before behind below between beyond during except inside near outside since through toward under until upon within without
because although though unless while whether either neither
monday tuesday wednesday thursday friday saturday sunday january february march april may june july august september october november december
able actually almost already also amazing answer anyway apparently awesome basically beautiful believe between bring broke called cancel care chance change chill close coming completely could definitely difference download easy enough especially exactly excited favorite feel feeling figure finally finish forget forgot found glad gonna guess heard help honestly idea important instead interesting job keep kind least leave less life listen literally lost meet meeting mind minute minutes moment month mostly name needs nobody normal number open order outside part pay person plan point pretty probably problem question quick quite rather reason remember reply rest seriously share side sleep someone sorry start started stay stop story stuff super supposed talk tell thing things though thought together totally tried trip turn understand update usually wait wake weird whatever wish wonder word worry yourself
"""

    val words: List<String> by lazy {
        RAW.split(Regex("\\s+")).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /** Common fixes applied when you press space (like iPhone autocorrect, but only for sure cases). */
    val autocorrect = mapOf(
        "i" to "I", "im" to "I'm", "ive" to "I've", "id" to "I'd", "dont" to "don't", "cant" to "can't", "wont" to "won't",
        "didnt" to "didn't", "doesnt" to "doesn't", "isnt" to "isn't", "wasnt" to "wasn't", "arent" to "aren't",
        "couldnt" to "couldn't", "shouldnt" to "shouldn't", "wouldnt" to "wouldn't", "youre" to "you're",
        "theyre" to "they're", "thats" to "that's", "whats" to "what's", "lets" to "let's", "teh" to "the",
        "adn" to "and", "taht" to "that", "becuase" to "because", "recieve" to "receive", "definately" to "definitely",
        "untill" to "until", "wich" to "which", "thier" to "their", "alot" to "a lot", "tommorow" to "tomorrow",
    )

    fun suggest(prefix: String, limit: Int = 2): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val p = prefix.lowercase()
        val out = words.asSequence().filter { it.startsWith(p) && it != p }.take(limit).toMutableList()
        autocorrect[p]?.let { if (it !in out) out.add(0, it) }
        val upper = prefix.first().isUpperCase()
        return out.take(limit).map { w -> if (upper && w.first().isLowerCase()) w.replaceFirstChar { it.uppercase() } else w }
    }
}
