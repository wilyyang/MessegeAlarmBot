package com.alarmbot.feature.mafia

import com.alarmbot.feature.MessageHandler
import com.alarmbot.util.timing.TimedTask
import com.alarmbot.util.timing.CountdownTimer
import com.alarmbot.model.*
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.IndividualRoomTextResponse
import com.alarmbot.engine.model.Message
import com.alarmbot.feature.mafia.MafiaMessages.GAME_ASSIGN_JOB
import com.alarmbot.feature.mafia.MafiaMessages.GAME_NOT_START_MORE_PLAYER
import com.alarmbot.feature.mafia.MafiaMessages.KILL_RESULT_NOT
import com.alarmbot.feature.mafia.MafiaMessages.MAGICIAN_GET_YOUR_JOB
import com.alarmbot.feature.mafia.MafiaMessages.VOTE_RESULT_NOT
import com.alarmbot.engine.model.Group2RoomTextResponse
import com.alarmbot.engine.model.None
import com.alarmbot.util.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class MafiaGameContent(
    override val commandChannel: Channel<Command>,
    private val scope : CoroutineScope
) : MessageHandler {
    override val contentsName: String = "마피아"
    private val contentsSimpleName: String = "마퍄"
    private var metaData: MafiaPlayMetaData = MafiaPlayMetaData()

    private val timer = CountdownTimer(scope)
    private val alarmTimer = CountdownTimer(scope)
    private val _stateFlow = MutableStateFlow<MafiaGameState>(MafiaGameState.End())

    private val _timerFlow = MutableStateFlow<TimedTask>(TimedTask(0) {})
    private val _alarmTimerFlow = MutableStateFlow<TimedTask>(TimedTask(0) {})
    private var agentUserRoomKey : ChatRoomKey? = null

    private val requestChannel = Channel<RequestData>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (request in requestChannel) {
                handleRequest(request)
            }
        }

        scope.launch {
            _timerFlow.collect { timeWork ->
                timer.start(timeWork)
            }
        }

        scope.launch {
            _alarmTimerFlow.collect { timeWork ->
                alarmTimer.start(timeWork)
            }
        }

        scope.launch { _stateFlow.collect(::onStateChanged) }
    }

    private suspend fun onStateChanged(state: MafiaGameState) {
        if (state !is MafiaGameState.Play) {
            Logger.e("[mafia.state] : ${state.korName}")
            endGame()
            return
        }

        Logger.e("[mafia.state] : ${state.korName} / ${state.time} s")
        when (state) {
            is MafiaGameState.Play.Wait -> enterWaitState(state)
            is MafiaGameState.Play.Check -> enterCheckState(state)
            is MafiaGameState.Play.AssignJob -> enterAssignJobState(state)
            is MafiaGameState.Play.Progress -> progressStateHandle(state)
        }
    }

    private suspend fun enterWaitState(state: MafiaGameState.Play.Wait) {
        state.players.add(Player.Unassigned(key = metaData.hostKey, name = metaData.hostName))
        _timerFlow.value = TimedTask(state.time) {
            if (state.players.size < MINIMUM_PLAYERS) {
                commandChannel.send(makeGroupCommand(MafiaMessages.gameEndWaitTimeOut(state.players.size)))
                _stateFlow.value = MafiaGameState.End()
            } else {
                commandChannel.send(makeGroupCommand(MafiaMessages.gameWaitTimeOutGoToCheck(state.players)))
                _stateFlow.value = state.toCheck()
            }
        }
        commandChannel.send(makeGroupCommand(MafiaMessages.hostStartGame(metaData.hostName)))
    }

    private suspend fun enterCheckState(state: MafiaGameState.Play.Check) {
        _timerFlow.value = TimedTask(state.time) {
            if (state.players.count { it.isCheck } < MINIMUM_PLAYERS) {
                commandChannel.send(makeGroupCommand(MafiaMessages.gameEndCheckTimeOut(state.players.size)))
                _stateFlow.value = MafiaGameState.End()
            } else {
                commandChannel.send(makeGroupCommand(MafiaMessages.gameCheckTimeOutGoToAssign(state.players)))
                _stateFlow.value = state.toAssignJob()
            }
        }
        commandChannel.send(makeGroupCommand(MafiaMessages.checkPlayer(metaData.hostName, state.players)))
    }

    private suspend fun enterAssignJobState(state: MafiaGameState.Play.AssignJob) {
        _timerFlow.value = TimedTask(state.time) { _stateFlow.value = state.toTalk() }
        commandChannel.send(makeGroupCommand(GAME_ASSIGN_JOB))
        state.assignJob(metaData.isBeginner)
        agentUserRoomKey = state.assignedPlayers
            .firstOrNull { it is Player.Assign.Agent }
            ?.let { ChatRoomKey(isGroupConversation = false, roomName = it.name, roomKey = it.name) }

        delay(ROLE_ASSIGNMENT_DELAY_MS.milliseconds)
        state.assignedPlayers.forEach { player ->
            metaData.allPlayers.add(player)
            sendRoleAssignment(player, confirmation = false)
        }
        delay(ROLE_CONFIRMATION_DELAY_MS.milliseconds)
        state.assignedPlayers.forEach { sendRoleAssignment(it, confirmation = true) }
        commandChannel.send(makeGroupCommand(MafiaMessages.missionList(metaData.missions)))
    }

    override suspend fun request(message : Message) {
        if(message is Message.Talk){
            val key = message.type.roomKey
            val chatRoomKey = if (key.toString() == GAME_KEY.roomKey) {
                GAME_KEY
            } else if (key == ChatRoomType.GroupRoom1.roomKey
                || key == ChatRoomType.AdminRoom.roomKey
            ) {
                null
            } else {
                ChatRoomKey(
                    isGroupConversation = false,
                    roomName = message.userName,
                    roomKey = key.toString()
                )
            }

            if(chatRoomKey != null){
                requestChannel.send(
                    RequestData(
                        chatRoomKey = chatRoomKey,
                        userName = message.userName,
                        userKey = message.userId.toString(),
                        text = message.text
                    )
                )
            }
        }
    }

    private suspend fun handleRequest(data: RequestData) {
        val chatRoomKey = data.chatRoomKey
        val userName = data.userName
        val userKey = data.userKey
        val text = data.text
        val localState = _stateFlow.value

        /**
         * 게임 시작
         */
        if(text == MafiaKeyword.HOST_PREFIX + contentsName || text == MafiaKeyword.HOST_PREFIX + contentsSimpleName) {
            val isBeginner = text == MafiaKeyword.HOST_PREFIX + contentsSimpleName
            if(localState is MafiaGameState.Play){
                val command = when (chatRoomKey.roomKey) {
                    ChatRoomType.GroupRoom2.roomKey.toString() -> Group2RoomTextResponse(MafiaMessages.GAME_ALREADY_START)
                    else -> None
                }
                commandChannel.send(command)
            }else{
                val key = when (chatRoomKey.roomKey) {
                    ChatRoomType.GroupRoom2.roomKey.toString() -> ChatRoomType.GroupRoom2.roomKey.toString()
                    else -> ""
                }

                if(key == ""){
                    return
                }else{
                    GAME_KEY = ChatRoomKey(isGroupConversation = true, roomName = MafiaKeyword.PLACEHOLDER_ROOM_NAME, roomKey = key)
                }
                startGame(name = userName, key = userKey, isBeginner = isBeginner)
            }
            return
        }

        /**
         * 남은 시간
         */
        if(chatRoomKey == GAME_KEY && text == "${MafiaKeyword.HOST_PREFIX}${contentsName}${MafiaKeyword.REMAINING_TIME}" && localState is MafiaGameState.Play){
            val currentSeconds = timer.getRemainingTime()
            if (localState.time != 0 && currentSeconds != 0) {
                commandChannel.send(
                    makeGroupCommand(
                        text = MafiaMessages.gameRemainingTime(
                            state = localState.korName, total = localState.time, remain = currentSeconds,
                            players = if(localState is MafiaGameState.Play.Progress){
                                localState.survivors
                            }else null
                        )
                    )
                )
            }
            return
        }

        /**
         * 참여 마감
         */
        if(chatRoomKey == GAME_KEY && text == MafiaKeyword.PARTICIPATE && localState !is MafiaGameState.Play.Wait){
            commandChannel.send(
                makeGroupCommand(MafiaMessages.GAME_WAIT_END)
            )
            return
        }

        /**
         * 마피아 대화 : return 없음!
         */
        if(!chatRoomKey.isGroupConversation && localState is MafiaGameState.Play.Progress){
            val chatUser = localState.survivors.firstOrNull{ it.isUser(userName,chatRoomKey) }
            if(chatUser != null){
                when(chatUser){
                    is Player.Assign.Mafia -> {
                        val mafias = localState.survivors.filterIsInstance<Player.Assign.Mafia>()
                        mafias.filter { it.name != chatUser.name }.forEach { mafia ->
                            commandChannel.send(
                                IndividualRoomTextResponse(
                                    userKey = ChatRoomKey(isGroupConversation = false, mafia.name, mafia.name),
                                    text = MafiaMessages.mafiaMessage(chatUser.name, text)
                                )
                            )
                        }
                        agentUserRoomKey?.let {
                            commandChannel.send(
                                IndividualRoomTextResponse(
                                    userKey = it,
                                    text = MafiaMessages.mafiaMessage("???", text)
                                )
                            )
                        }
                    }
                    is Player.Assign.Doctor -> {
                        val target = if(text.startsWith("@")){
                            text.substring(1).trim()
                        }else{
                            text
                        }
                        val targetUser = localState.survivors.firstOrNull { it.name != chatUser.name && it.name == target}
                        if(targetUser != null){
                            chatUser.saveTarget = target

                            commandChannel.send(
                                IndividualRoomTextResponse(
                                    userKey = ChatRoomKey(isGroupConversation = false, chatUser.name, chatUser.name),
                                    text = MafiaMessages.doctorMessage(chatUser.name, text)
                                )
                            )
                        }
                    }

                    is Player.Assign.Bodyguard -> {
                        val target = if(text.startsWith("@")){
                            text.substring(1).trim()
                        }else{
                            text
                        }
                        val targetUser = localState.survivors.firstOrNull { it.name != chatUser.name && it.name == target}
                        if(targetUser != null){
                            chatUser.guardTarget = target

                            commandChannel.send(
                                IndividualRoomTextResponse(
                                    userKey = ChatRoomKey(isGroupConversation = false, chatUser.name, chatUser.name),
                                    text = MafiaMessages.bodyguardMessage(chatUser.name, text)
                                )
                            )
                        }
                    }

                    else -> {}
                }
            }
        }

        /**
         * 게임 종료
         */
        if(chatRoomKey == GAME_KEY && text == "${MafiaKeyword.HOST_PREFIX}${contentsName}${MafiaKeyword.END}" && userKey == metaData.hostKey) {
            if(localState is MafiaGameState.Play){
                commandChannel.send(makeGroupCommand(MafiaMessages.GAME_END_COMMAND))
                _stateFlow.value = MafiaGameState.End()
            }
            return
        }

        /**
         * 게임 상태에 따른 대화
         */
        when(localState){
            is MafiaGameState.Play.Wait -> {
                if(chatRoomKey == GAME_KEY){
                    if(text == MafiaKeyword.PARTICIPATE){
                        localState.players.let { players ->
                            val isNewUser = players.firstOrNull { it.name == userName } == null
                            if(isNewUser && players.size < 8){
                                players.add(Player.Unassigned(key = userKey, name = userName))
                                commandChannel.send(
                                    makeGroupCommand(
                                        text = MafiaMessages.userInviteGame(
                                            userName = userName,
                                            players = players
                                        )
                                    )
                                )
                                if(players.size == 8){
                                    _stateFlow.value = localState.toCheck()
                                }
                            }
                        }
                    }else if(text == "${MafiaKeyword.HOST_PREFIX}${MafiaKeyword.PARTICIPATE}${MafiaKeyword.END}" && userKey == metaData.hostKey){
                        if(localState.players.size < 4){
                            commandChannel.send(makeGroupCommand(GAME_NOT_START_MORE_PLAYER))
                        }else{
                            _stateFlow.value = localState.toCheck()
                        }
                    }
                }
            }

            is MafiaGameState.Play.Check -> {
                if(!chatRoomKey.isGroupConversation){
                    if(text == MafiaKeyword.CHECK){
                        localState.players.let { players ->
                            players.firstOrNull { it.isUser(userName, chatRoomKey) }?.let { player ->
                                if(!player.isCheck){
                                    player.isCheck = true

                                    commandChannel.send(makeGroupCommand(MafiaMessages.userCheckGame(player.name)))

                                    val checkedSize = players.count { it.isCheck }
                                    if(checkedSize == players.size){
                                        _stateFlow.value = localState.toAssignJob()
                                    }
                                }
                            }
                        }
                    }
                }
            }

            is MafiaGameState.Play.Progress -> {
                if(chatRoomKey == GAME_KEY || !chatRoomKey.isGroupConversation){
                    progressStateMessage(isMainChat = chatRoomKey == GAME_KEY, state = localState, userName = userName, text = text)
                }
            }

            else -> {}
        }
    }


    private suspend fun progressStateHandle(state : MafiaGameState.Play.Progress){
        when(state){
            is MafiaGameState.Play.Progress.CitizenTime.Talk -> {
                metaData.playStep += 1
                delay(1000.milliseconds)
                _timerFlow.value = TimedTask(state.time){
                    _stateFlow.value = state.toVote()
                }
                commandChannel.send(makeGroupCommand(text = MafiaMessages.gameStateTalk(state.time)))
            }

            is MafiaGameState.Play.Progress.CitizenTime.Vote -> {
                delay(1000.milliseconds)
                _timerFlow.value = TimedTask(state.time){
                    _stateFlow.value = state.toVoteComplete()
                }

                _alarmTimerFlow.value = TimedTask(state.time - 10){
                    commandChannel.send(makeGroupCommand(text = MafiaMessages.gameVoteCompleteSoon()))
                }
                commandChannel.send(makeGroupCommand(text = MafiaMessages.gameStateVote(state.time)))
            }

            is MafiaGameState.Play.Progress.CitizenTime.VoteComplete -> {
                delay(2000.milliseconds)
                _timerFlow.value = TimedTask(state.time){}
                _alarmTimerFlow.value = TimedTask(state.time){}

                state.votedCount.let { counts ->
                    val vote = if(counts.isEmpty()){
                        null
                    }else if(counts.size == 1){
                        counts[0]
                    }else{
                        if(counts[0].second == counts[1].second){
                            null
                        }else{
                            counts[0]
                        }
                    }

                    if(vote == null){
                        commandChannel.send(makeGroupCommand(VOTE_RESULT_NOT))
                        _stateFlow.value = state.toKill()
                    }else{
                        val votedMan = state.survivors.firstOrNull{it.name == vote.first}
                        if(votedMan == null){
                            commandChannel.send(makeGroupCommand(VOTE_RESULT_NOT))
                            _stateFlow.value = state.toKill()
                        }else{
                            _stateFlow.value = state.toDetermine(votedMan)
                        }
                    }
                }
            }
            is MafiaGameState.Play.Progress.CitizenTime.Determine -> {
                delay(2000.milliseconds)
                _timerFlow.value = TimedTask(state.time) {}

                val bodyguard = state.survivors.firstOrNull { it is Player.Assign.Bodyguard }
                if (bodyguard != null && bodyguard is Player.Assign.Bodyguard
                    && bodyguard.name != state.votedMan.name && bodyguard.guardTarget == state.votedMan.name)
                {
                    commandChannel.send(makeGroupCommand(VOTE_RESULT_NOT))
                    _stateFlow.value = state.toKill()
                    return
                }

                state.votedMan.isSurvive = false
                state.survivors.removeIf { it.name == state.votedMan.name }
                commandChannel.send(makeGroupCommand(MafiaMessages.voteKillUser(state.votedMan.name)))

                delay(2000.milliseconds)
                when(state.votedMan){
                    is Player.Assign.Fool -> {
                        commandChannel.send(makeGroupCommand(MafiaMessages.winFool(state.votedMan.name, metaData.allPlayers)))
                        _stateFlow.value = MafiaGameState.End()
                    }

                    is Player.Assign.Citizen,
                    is Player.Assign.Politician,
                    is Player.Assign.Agent,
                    is Player.Assign.Doctor,
                    is Player.Assign.Bodyguard,
                    is Player.Assign.Shaman,
                    is Player.Assign.Soldier,
                    is Player.Assign.Magician,
                    is Player.Assign.Police -> {
                        val mafiaCount = state.survivors.count { it is Player.Assign.Mafia }
                        val citizenCount = state.survivors.count { it !is Player.Assign.Mafia }

                        if(mafiaCount == citizenCount){
                            commandChannel.send(makeGroupCommand(MafiaMessages.winMafia(state.votedMan.name, metaData.allPlayers)))
                            _stateFlow.value = MafiaGameState.End()
                        }else{
                            _stateFlow.value = state.toKill()
                        }
                    }

                    is Player.Assign.Mafia -> {
                        val mafiaCount = state.survivors.count { it is Player.Assign.Mafia }
                        if(mafiaCount == 0){
                            commandChannel.send(makeGroupCommand(MafiaMessages.winCitizen(state.votedMan.name, metaData.allPlayers)))
                            _stateFlow.value = MafiaGameState.End()
                        }else{
                            _stateFlow.value = state.toKill()
                        }
                    }
                }
            }

            is MafiaGameState.Play.Progress.MafiaTime.Kill -> {
                delay(1000.milliseconds)
                _timerFlow.value = TimedTask(state.time){
                    _stateFlow.value = state.toKillComplete()
                }

                _alarmTimerFlow.value = TimedTask(state.time - 10){
                    commandChannel.send(makeGroupCommand(text = MafiaMessages.gameKillCompleteSoon()))
                }
                commandChannel.send(makeGroupCommand(text = MafiaMessages.gameStateKill(state.time)))
            }

            is MafiaGameState.Play.Progress.MafiaTime.KillComplete -> {
                delay(2000.milliseconds)
                _timerFlow.value = TimedTask(state.time){}
                _alarmTimerFlow.value = TimedTask(state.time){}
                state.targetedCount.let { counts ->
                    val target = if(counts.isEmpty()){
                        null
                    }else if(counts.size == 1){
                        counts[0]
                    }else{
                        if(counts[0].second == counts[1].second){
                            null
                        }else{
                            counts[0]
                        }
                    }

                    if(target == null){
                        commandChannel.send(makeGroupCommand(KILL_RESULT_NOT))
                        _stateFlow.value = state.toInvestigateTime()
                    }else{
                        val targetedMan = state.survivors.firstOrNull{it.name == target.first}
                        if(targetedMan == null){
                            commandChannel.send(makeGroupCommand(KILL_RESULT_NOT))
                            _stateFlow.value = state.toInvestigateTime()
                        }else{
                            _stateFlow.value = state.toDetermine(targetedMan)
                        }
                    }
                }
            }

            is MafiaGameState.Play.Progress.MafiaTime.Determine -> {
                delay(2000.milliseconds)
                _timerFlow.value = TimedTask(state.time) {}

                val doctor = state.survivors.firstOrNull { it is Player.Assign.Doctor }
                if(doctor != null && doctor is Player.Assign.Doctor
                    && doctor.name != state.targetedMan.name && doctor.saveTarget == state.targetedMan.name)
                {
                    commandChannel.send(makeGroupCommand(KILL_RESULT_NOT))
                    _stateFlow.value = state.toInvestigateTime()
                    return
                }

                state.targetedMan.isSurvive = false
                state.survivors.removeIf { it.name == state.targetedMan.name }
                commandChannel.send(makeGroupCommand(MafiaMessages.mafiaKillUser(state.targetedMan.name)))
                delay(2000.milliseconds)

                if(state.targetedMan is Player.Assign.Soldier){
                    state.mafias.shuffled().getOrNull(0)?.let { soldierTarget ->
                        soldierTarget.isSurvive = false
                        state.survivors.removeIf { it.name == soldierTarget.name }

                        commandChannel.send(
                            makeGroupCommand(
                                MafiaMessages.soldierKilledMessage(
                                    name = soldierTarget.name,
                                    soldier = state.targetedMan.name
                                )
                            )
                        )
                        delay(1000.milliseconds)
                    }
                }

                val mafiaCount = state.survivors.count { it is Player.Assign.Mafia }
                val citizenCount = state.survivors.count { it !is Player.Assign.Mafia }

                if(mafiaCount == 0){
                    commandChannel.send(makeGroupCommand(MafiaMessages.winCitizenWithSoldier(state.targetedMan.name, metaData.allPlayers)))
                    _stateFlow.value = MafiaGameState.End()
                }else if(mafiaCount == citizenCount){
                    commandChannel.send(makeGroupCommand(MafiaMessages.winMafia(state.targetedMan.name, metaData.allPlayers)))
                    _stateFlow.value = MafiaGameState.End()
                }else{
                    _stateFlow.value = state.toInvestigateTime()
                }
            }

            is MafiaGameState.Play.Progress.InvestigateTime -> {
                _timerFlow.value = TimedTask(state.time) {}
                _stateFlow.value = state.toTalk()
            }
        }
    }

    private suspend fun progressStateMessage(isMainChat : Boolean, state : MafiaGameState.Play.Progress, userName : String, text : String){
        when(state){
            is MafiaGameState.Play.Progress.CitizenTime.Talk -> {
                if(isMainChat && text == MafiaKeyword.SKIP && userName == metaData.hostName){
                    _stateFlow.value = state.toVote()
                }

                if(!isMainChat){
                    val currentUser = state.survivors.firstOrNull { it.name == userName }
                    if(currentUser is Player.Assign.Magician){

                        if(metaData.playStep < 2){
                            commandChannel.send(
                                IndividualRoomTextResponse(
                                    userKey = ChatRoomKey(isGroupConversation = false, currentUser.name, currentUser.name),
                                    text = MafiaMessages.MAGICIAN_TOO_EARLY
                                )
                            )
                            return
                        }

                        val target = if(text.startsWith("@")){
                            text.substring(1).trim()
                        }else{
                            text
                        }

                        val targetUser = state.survivors.firstOrNull { it.name == target && currentUser.name != target}

                        when(targetUser){
                            is Player.Assign.Mafia -> {
                                targetUser.isSurvive = false
                                state.survivors.removeIf { targetUser.name == it.name }

                                val newJob = currentUser.toMafia()
                                metaData.allPlayers.removeIf { currentUser.name == it.name }
                                metaData.allPlayers.add(newJob)
                                state.survivors.removeIf { currentUser.name == it.name }
                                state.survivors.add(newJob)

                                commandChannel.send(makeGroupCommand(MafiaMessages.magicianKillMafia(targetUser.name)))

                                val mafiaCount = state.survivors.count { it is Player.Assign.Mafia }
                                val citizenCount = state.survivors.count { it !is Player.Assign.Mafia }

                                if(mafiaCount >= citizenCount){
                                    commandChannel.send(makeGroupCommand(MafiaMessages.winMagic(metaData.allPlayers)))
                                    _stateFlow.value = MafiaGameState.End()
                                }
                            }
                            is Player.Assign -> {
                                val targetInit = Player.Unassigned(targetUser.name, targetUser.key)
                                targetInit.isCheck = true
                                val targetNewJob = targetInit.toCitizen()
                                metaData.allPlayers.removeIf { targetUser.name == it.name }
                                metaData.allPlayers.add(targetNewJob)
                                state.survivors.removeIf { targetUser.name == it.name }
                                state.survivors.add(targetNewJob)

                                val newJob = currentUser.toCitizen(targetUser.job)
                                metaData.allPlayers.removeIf { currentUser.name == it.name }
                                metaData.allPlayers.add(newJob)
                                state.survivors.removeIf { currentUser.name == it.name }
                                state.survivors.add(newJob)

                                if (targetUser is Player.Assign.Agent) {
                                    agentUserRoomKey = ChatRoomKey(
                                        isGroupConversation = false,
                                        roomName = currentUser.name,
                                        roomKey = currentUser.name
                                    )
                                }

                                commandChannel.send(
                                    IndividualRoomTextResponse(
                                        userKey = ChatRoomKey(isGroupConversation = false, targetUser.name, targetUser.name),
                                        text = MAGICIAN_GET_YOUR_JOB
                                    )
                                )

                                delay(1000.milliseconds)

                                commandChannel.send(
                                    IndividualRoomTextResponse(
                                        userKey = ChatRoomKey(isGroupConversation = false, currentUser.name, currentUser.name),
                                        text = MafiaMessages.magicianHaveJob(targetUser.job.korName)
                                    )
                                )
                            }
                            else -> {}
                        }
                    }
                }
            }

            is MafiaGameState.Play.Progress.CitizenTime.Vote -> {
                if(isMainChat && text == MafiaKeyword.SKIP && userName == metaData.hostName){
                    _stateFlow.value = state.toVoteComplete()
                    return
                }

                val target = if(text.startsWith("@")){
                    text.substring(1).trim()
                }else{
                    text
                }

                val surviveUser = state.survivors.firstOrNull { it.name == userName && it.votedName.isBlank() }
                val isTargetSurviveAndNotUser = state.survivors.firstOrNull { it.name != userName && it.name == target} != null
                if(isMainChat && surviveUser != null && isTargetSurviveAndNotUser){
                    surviveUser.votedName = target
                    commandChannel.send(makeGroupCommand(text = MafiaMessages.userVote(userName = userName, voteName = target)))

                    val voteCount = state.survivors.count { it.votedName.isNotBlank() }
                    if(voteCount == state.survivors.size){
                        _stateFlow.value = state.toVoteComplete()
                    }
                }
            }

            is MafiaGameState.Play.Progress.MafiaTime.Kill -> {
                if(!isMainChat){
                    val target = if(text.startsWith("@")){
                        text.substring(1).trim()
                    }else{
                        text
                    }

                    val currentUser = state.survivors.firstOrNull { it.name == userName }
                    when(currentUser){
                        is Player.Assign.Mafia -> {
                            val isTargetNotMafia = state.survivors.firstOrNull { it.name == target && it !is Player.Assign.Mafia } != null

                            if(currentUser.targetedName.isBlank() && isTargetNotMafia){
                                currentUser.targetedName = target

                                commandChannel.send(
                                    IndividualRoomTextResponse(
                                        userKey = ChatRoomKey(isGroupConversation = false, currentUser.name, currentUser.name),
                                        text = "${currentUser.name}님이 ${target}을 지목했습니다."
                                    )
                                )
                            }
                        }
                        is Player.Assign.Police -> {
                            if(!currentUser.isInvestigate){
                                val targetUser = state.survivors.firstOrNull { it.name == target && currentUser.name != target}

                                if(targetUser != null){
                                    currentUser.isInvestigate = true
                                    commandChannel.send(
                                        IndividualRoomTextResponse(
                                            userKey = ChatRoomKey(isGroupConversation = false, currentUser.name, currentUser.name),
                                            text = MafiaMessages.policeMessage(name = target, isMafia = targetUser is Player.Assign.Mafia)
                                        )
                                    )
                                }
                            }
                        }
                        is Player.Assign.Shaman -> {
                            if(!currentUser.isPossess){
                                val targetUser = metaData.allPlayers.firstOrNull { it.name == target && currentUser.name != target}

                                if(targetUser != null && targetUser is Player.Assign && !targetUser.isSurvive){
                                    currentUser.isPossess = true
                                    commandChannel.send(
                                        IndividualRoomTextResponse(
                                            userKey = ChatRoomKey(isGroupConversation = false, currentUser.name, currentUser.name),
                                            text = MafiaMessages.shamanMessage(name = target, job = targetUser.job.korName)
                                        )
                                    )
                                }
                            }
                        }
                        else -> {}
                    }
                }
            }
            else -> {}
        }
    }

    private suspend fun startGame(name: String, key: String, isBeginner : Boolean) {
        timer.stop()
        val missions = arrayOfMafiaMissions.toList().shuffled().take(6)
        val mission = missions[0]
        metaData = MafiaPlayMetaData(
            isStart = true,
            isBeginner = isBeginner,
            hostName = name,
            hostKey = key,
            mission = mission,
            missions = missions.shuffled()
        )
        _stateFlow.value = MafiaGameState.Play.Wait()
    }

    private suspend fun sendRoleAssignment(player: Player, confirmation: Boolean) {
        commandChannel.send(
            IndividualRoomTextResponse(
                userKey = ChatRoomKey(false, player.name, player.name),
                text = player.assignmentMessage(metaData.mission, confirmation),
                delayMilliSeconds = ROLE_MESSAGE_DELAY_MILLIS
            )
        )
    }

    private suspend fun endGame() {
        timer.stop()
        agentUserRoomKey = null
        // The initial End state is emitted on startup; only reveal after a real game.
        if (metaData.isStart) {
            commandChannel.send(makeGroupCommand(text = MafiaMessages.missionReveal(metaData.mission)))
        }
        metaData = MafiaPlayMetaData()
    }

    private companion object {
        const val MINIMUM_PLAYERS = 4
        const val ROLE_ASSIGNMENT_DELAY_MS = 2_000L
        const val ROLE_CONFIRMATION_DELAY_MS = 1_000L
        const val ROLE_MESSAGE_DELAY_MILLIS = 1_000L
    }
}
