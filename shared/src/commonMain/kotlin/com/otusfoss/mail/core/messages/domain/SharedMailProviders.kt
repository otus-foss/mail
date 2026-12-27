package com.otusfoss.mail.core.messages.domain

/**
 * The registrable domains of the common providers where anyone can get an address, so an address
 * there says nothing about who owns the provider's site. Each line is one provider.
 */
internal val SHARED_MAIL_PROVIDERS: Set<String> =
    """
    gmail.com googlemail.com
    outlook.com outlook.de outlook.fr outlook.it outlook.es outlook.at outlook.be outlook.dk outlook.jp
    hotmail.com hotmail.de hotmail.fr hotmail.it hotmail.es hotmail.ch hotmail.be hotmail.nl hotmail.se hotmail.co.uk
    live.com live.de live.fr live.it live.nl live.be live.at live.se live.dk live.no live.ca live.co.uk live.com.au
    msn.com
    yahoo.com yahoo.de yahoo.fr yahoo.it yahoo.es yahoo.ca yahoo.in yahoo.ie yahoo.se yahoo.pl yahoo.gr yahoo.ro
    yahoo.co.uk yahoo.co.in yahoo.co.jp yahoo.com.au yahoo.com.br yahoo.com.mx yahoo.com.ar ymail.com rocketmail.com
    aol.com aol.de aol.fr aol.co.uk aim.com
    icloud.com me.com mac.com
    proton.me protonmail.com protonmail.ch pm.me
    gmx.com gmx.net gmx.de gmx.at gmx.ch gmx.fr gmx.co.uk
    web.de
    mail.com email.com
    zoho.com zoho.eu zoho.in zohomail.com zohomail.eu zohomail.in
    yandex.com yandex.ru yandex.by yandex.kz yandex.ua yandex.com.tr ya.ru
    mail.ru inbox.ru list.ru bk.ru
    fastmail.com fastmail.fm
    bluewin.ch bluemail.ch
    t-online.de
    freenet.de
    posteo.de posteo.net
    mailbox.org
    tuta.com tuta.io tutamail.com tutanota.com tutanota.de
    hey.com
    qq.com
    163.com 126.com
    """.trim().split(Regex("\\s+")).toSet()
