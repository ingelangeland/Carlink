package no.carlink

/**
 * Den samme musa under et annet tjenestenavn. Slått av i manifestet; [MouseRescue] tar den i bruk når Android har låst den vanlige
 * (se MouseRules). Navnet begynner med vilje ikke på «JoyMouseService»: 3.9.0 fjerner den teksten fra Androids liste.
 */
class BackupMouse : JoyMouseService()
