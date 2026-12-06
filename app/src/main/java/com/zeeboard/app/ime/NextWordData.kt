package com.zeeboard.app.ime

/** Small built-in next-word table used until your own typing has taught the keyboard better. */
object NextWordData {
    val starters = listOf("the", "i", "to", "and", "it", "you", "is", "in", "a", "of")

    val continuations: Map<String, List<String>> = mapOf(
        "i" to listOf("am", "have", "will", "think", "can", "was"),
        "you" to listOf("are", "can", "have", "will", "know", "need"),
        "we" to listOf("are", "have", "can", "will", "need", "should"),
        "they" to listOf("are", "have", "will", "were", "said", "can"),
        "it" to listOf("is", "was", "will", "would", "has", "can"),
        "he" to listOf("is", "was", "has", "will", "said", "can"),
        "she" to listOf("is", "was", "has", "will", "said", "can"),
        "the" to listOf("same", "first", "best", "most", "other", "following"),
        "a" to listOf("lot", "few", "little", "good", "new", "bit"),
        "to" to listOf("be", "the", "do", "get", "make", "see"),
        "of" to listOf("the", "course", "my", "this", "that", "our"),
        "in" to listOf("the", "a", "this", "my", "order", "case"),
        "on" to listOf("the", "my", "this", "time", "it", "a"),
        "for" to listOf("the", "a", "me", "you", "your", "this"),
        "with" to listOf("the", "you", "a", "me", "my", "your"),
        "is" to listOf("a", "the", "not", "it", "this", "that"),
        "are" to listOf("you", "the", "not", "we", "they", "there"),
        "was" to listOf("a", "the", "not", "it", "very", "just"),
        "have" to listOf("a", "to", "been", "the", "you", "no"),
        "will" to listOf("be", "you", "not", "have", "see", "do"),
        "can" to listOf("you", "be", "not", "i", "we", "do"),
        "do" to listOf("you", "not", "it", "that", "this", "the"),
        "not" to listOf("sure", "a", "the", "going", "yet", "really"),
        "thank" to listOf("you", "god", "goodness"),
        "thanks" to listOf("for", "a", "so", "again"),
        "good" to listOf("morning", "night", "evening", "luck", "idea", "job"),
        "see" to listOf("you", "the", "it", "what", "if", "that"),
        "let" to listOf("me", "us", "you", "them", "it"),
        "how" to listOf("are", "much", "many", "do", "to", "about"),
        "what" to listOf("is", "are", "do", "time", "about", "happened"),
        "where" to listOf("are", "is", "do", "did", "can"),
        "when" to listOf("you", "i", "we", "will", "are", "is"),
        "please" to listOf("let", "send", "call", "check", "help", "tell"),
        "if" to listOf("you", "i", "we", "it", "not", "the"),
        "and" to listOf("the", "i", "then", "it", "we", "a"),
        "but" to listOf("i", "it", "the", "you", "we", "not"),
        "my" to listOf("name", "phone", "friend", "own", "life", "best"),
        "your" to listOf("name", "phone", "own", "best", "friend", "help"),
        "going" to listOf("to", "on", "out", "home", "back", "for"),
        "want" to listOf("to", "you", "a", "the", "some", "more"),
        "need" to listOf("to", "a", "you", "the", "some", "help"),
        "just" to listOf("a", "the", "to", "got", "like", "wanted"),
        "this" to listOf("is", "will", "was", "one", "time", "week"),
        "that" to listOf("is", "was", "i", "the", "you", "it")
    )
}
